package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.queries.CloseHikeRequest
import java.time.Clock

class CloseHikeHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
    private val events: HmsEventPublisher,
    private val clock: Clock = Clock.systemDefaultZone(),
) : CloseHike {
    override fun closeHike(request: CloseHikeRequest) {
        val actor = authentication.authenticatedEmail()
        if (actor == null || HmsRole.SYSTEM !in authentication.roles(actor)) {
            throw CommandRejectedException("La fermeture automatique est réservée à une exécution interne")
        }
        val hike = repository.findHike(request.hikeId) ?: return
        if (hike.state !in setOf(HikeState.OPEN, HikeState.FULL) || clock.instant().isBefore(hike.registrationDeadline.toInstant())) return
        repository.transaction {
            val current = repository.findHike(request.hikeId) ?: return@transaction
            if (current.state in setOf(HikeState.OPEN, HikeState.FULL) && !clock.instant().isBefore(current.registrationDeadline.toInstant())) {
                repository.saveHike(current.copy(state = HikeState.CLOSED, changedBy = actor))
            }
        }
        val closed = repository.findHike(request.hikeId)
        if (closed?.state == HikeState.CLOSED) {
            events.publish(HmsEvent("hike", hike.id.toString(), hike.state.name, HikeState.CLOSED.name, actor))
        }
    }
}
