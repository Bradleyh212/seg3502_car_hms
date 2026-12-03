package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.queries.CancelSignUpRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.ListMyRegistrationsRequest
import ca.uottawa.seg3102.carhms.application.dtos.results.RegistrationSummary
import java.time.Clock
import java.util.UUID

class CancelSignUpHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
    private val email: HmsEmailGateway,
    private val events: HmsEventPublisher,
    private val clock: Clock = Clock.system(CAR_HMS_BUSINESS_ZONE),
) : CancelSignUp {
    override fun listMyRegistrations(request: ListMyRegistrationsRequest): List<RegistrationSummary> {
        requireHiker(request.hikerEmail)
        return repository.registrationsForHiker(request.hikerEmail)
            .sortedBy { it.registeredAt }
            .mapNotNull { registration ->
                val hike = repository.findHike(registration.hikeId) ?: return@mapNotNull null
                val trail = repository.findTrail(hike.trailId) ?: return@mapNotNull null
                val cancellableStatus = registration.status == RegistrationStatus.CONFIRMED || registration.status == RegistrationStatus.WAITLISTED
                RegistrationSummary(
                    hikeId = hike.id,
                    hikeTitle = hike.title,
                    trailName = trail.name,
                    startsAt = hike.startsAt,
                    registrationDeadline = hike.registrationDeadline,
                    registeredAt = registration.registeredAt,
                    status = registration.status,
                    canCancel = cancellableStatus && clock.instant().isBefore(hike.registrationDeadline.toInstant()) &&
                        hike.state !in setOf(HikeState.CLOSED, HikeState.CANCELLED),
                )
            }
    }

    override fun cancelSignUp(request: CancelSignUpRequest) {
        val actor = requireHiker(request.hikerEmail)
        val (hike, reopened) = repository.transaction {
            val hike = repository.findHike(request.hikeId) ?: reject("Randonnée introuvable")
            val registration = repository.findRegistration(hike.id, request.hikerEmail)
                ?: reject("Aucune inscription à annuler")
            if (registration.status !in setOf(RegistrationStatus.CONFIRMED, RegistrationStatus.WAITLISTED)) {
                reject("Cette inscription ne peut plus être annulée")
            }
            if (!clock.instant().isBefore(hike.registrationDeadline.toInstant())) reject("La date limite d’annulation est passée")
            if (hike.state !in setOf(HikeState.OPEN, HikeState.FULL)) reject("La randonnée n’accepte plus les annulations d’inscription")
            repository.saveRegistration(registration.copy(status = RegistrationStatus.CANCELLED, changedBy = actor))
            val operation = UUID.randomUUID()
            email.enqueue("cancel-signup:$operation", registration.hikerEmail, "Inscription annulée",
                "Votre inscription pour «${hike.title}» est annulée.")
            if (registration.status != RegistrationStatus.CONFIRMED) return@transaction hike to false

            val remaining = repository.registrationsForHike(hike.id)
            val firstWaiting = remaining.filter { it.status == RegistrationStatus.WAITLISTED }
                .minByOrNull { it.registeredAt.toInstant() }
            if (firstWaiting != null) {
                repository.saveRegistration(firstWaiting.copy(status = RegistrationStatus.CONFIRMED, changedBy = actor))
                email.enqueue("promote:$operation", firstWaiting.hikerEmail, "Place confirmée",
                    "Vous êtes promu de la liste d’attente pour «${hike.title}».")
                return@transaction hike to false
            }

            val confirmed = remaining.count { it.status == RegistrationStatus.CONFIRMED }
            val reopened = hike.state == HikeState.FULL && confirmed < hike.capacity
            if (reopened) repository.saveHike(hike.copy(state = HikeState.OPEN, changedBy = actor))
            hike to reopened
        }
        if (reopened) {
            events.publish(HmsEvent("hike", hike.id.toString(), HikeState.FULL.name, HikeState.OPEN.name, actor))
        }
    }

    private fun requireHiker(email: String): String {
        val actor = authentication.authenticatedEmail()
        if (actor == null || !actor.equals(email, true) || HmsRole.HIKER !in authentication.roles(actor)) {
            reject("Cette opération exige l’identité du randonneur authentifié")
        }
        return actor
    }

    private fun reject(message: String): Nothing = throw CommandRejectedException(message)
}
