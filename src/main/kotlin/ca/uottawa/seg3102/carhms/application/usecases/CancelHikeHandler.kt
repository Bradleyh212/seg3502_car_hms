package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.queries.CancelHikeRequest
import java.time.Clock

class CancelHikeHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
    private val email: HmsEmailGateway,
    private val events: HmsEventPublisher,
    private val clock: Clock = Clock.system(CAR_HMS_BUSINESS_ZONE),
) : CancelHike {
    override fun cancelHike(request: CancelHikeRequest) {
        val actor = authentication.authenticatedEmail()
        val isAdmin = actor != null && HmsRole.ADMINISTRATOR in authentication.roles(actor)
        if (actor == null || !actor.equals(request.actorEmail, true) ||
            (!isAdmin && HmsRole.ORGANIZER !in authentication.roles(actor))
        ) reject("L’annulation exige l’organisateur authentifié ou un administrateur")
        if (request.reason.isBlank()) reject("Un motif d’annulation est obligatoire")

        val (hike, cancelledRegistrations) = repository.transaction {
            val current = repository.findHike(request.hikeId) ?: reject("Randonnée introuvable")
            if (!isAdmin && !current.organizerEmail.equals(actor, true)) throw AccessRejected("Seul l’organisateur responsable ou un administrateur peut annuler")
            if (!current.startsAt.toInstant().isAfter(clock.instant())) reject("Une randonnée déjà commencée ne peut pas être annulée")
            if (current.state == HikeState.CANCELLED) reject("La randonnée est déjà annulée")
            repository.saveHike(current.copy(state = HikeState.CANCELLED, cancellationReason = request.reason.trim(), changedBy = actor))
            val changed = repository.registrationsForHike(request.hikeId).filter {
                it.status == RegistrationStatus.CONFIRMED || it.status == RegistrationStatus.WAITLISTED
            }
            changed.forEach { registration ->
                repository.saveRegistration(registration.copy(status = RegistrationStatus.CANCELLED, changedBy = actor))
            }
            current to changed
        }
        cancelledRegistrations.forEach { registration ->
            email.send(
                registration.hikerEmail,
                "Randonnée annulée",
                "La randonnée «${hike.title}» est annulée. Motif : ${request.reason.trim()}",
            )
        }
        events.publish(HmsEvent("hike", hike.id.toString(), hike.state.name, HikeState.CANCELLED.name, actor, request.reason.trim()))
    }

    private fun reject(message: String): Nothing = throw CommandRejectedException(message)
}
