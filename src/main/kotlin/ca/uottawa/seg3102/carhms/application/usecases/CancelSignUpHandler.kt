package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.queries.CancelSignUpRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.ListMyRegistrationsRequest
import ca.uottawa.seg3102.carhms.application.dtos.results.RegistrationSummary
import java.time.Clock

class CancelSignUpHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
    private val email: HmsEmailGateway,
    private val events: HmsEventPublisher,
    private val clock: Clock = Clock.systemDefaultZone(),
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
        val hike = repository.findHike(request.hikeId) ?: reject("Randonnée introuvable")
        val registration = repository.findRegistration(request.hikeId, request.hikerEmail)
            ?: reject("Aucune inscription à annuler")
        if (registration.status !in setOf(RegistrationStatus.CONFIRMED, RegistrationStatus.WAITLISTED)) {
            reject("Cette inscription ne peut plus être annulée")
        }
        if (!clock.instant().isBefore(hike.registrationDeadline.toInstant())) reject("La date limite d’annulation est passée")
        if (hike.state !in setOf(HikeState.OPEN, HikeState.FULL)) reject("La randonnée n’accepte plus les annulations d’inscription")

        val promotion = repository.transaction {
            val currentHike = repository.findHike(request.hikeId) ?: reject("Randonnée introuvable")
            val currentRegistration = repository.findRegistration(request.hikeId, request.hikerEmail)
                ?: reject("Aucune inscription à annuler")
            if (currentRegistration.status !in setOf(RegistrationStatus.CONFIRMED, RegistrationStatus.WAITLISTED)) {
                reject("Cette inscription ne peut plus être annulée")
            }
            repository.saveRegistration(currentRegistration.copy(status = RegistrationStatus.CANCELLED, changedBy = actor))
            if (currentRegistration.status != RegistrationStatus.CONFIRMED) return@transaction null

            val firstWaiting = repository.registrationsForHike(request.hikeId)
                .filter { it.status == RegistrationStatus.WAITLISTED }
                .minByOrNull { it.registeredAt }
            if (firstWaiting != null) {
                repository.saveRegistration(firstWaiting.copy(status = RegistrationStatus.CONFIRMED, changedBy = actor))
                firstWaiting
            } else {
                val confirmed = repository.registrationsForHike(request.hikeId).count { it.status == RegistrationStatus.CONFIRMED }
                if (currentHike.state == HikeState.FULL && confirmed < currentHike.capacity) {
                    repository.saveHike(currentHike.copy(state = HikeState.OPEN, changedBy = actor))
                }
                null
            }
        }
        promotion?.let {
            val title = repository.findHike(request.hikeId)?.title.orEmpty()
            email.send(it.hikerEmail, "Place confirmée", "Vous êtes promu de la liste d’attente pour «$title»." )
        }
        val updatedHike = repository.findHike(request.hikeId) ?: hike
        if (updatedHike.state == HikeState.OPEN && updatedHike.changedBy == actor && hike.state == HikeState.FULL) {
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
