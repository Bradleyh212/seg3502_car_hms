package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.queries.CloseHikeRequest
import java.time.Clock

class CloseHikeHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
    private val events: HmsEventPublisher,
    private val clock: Clock = Clock.system(CAR_HMS_BUSINESS_ZONE),
) : CloseHike {
    override fun closeHike(request: CloseHikeRequest) {
        val actor = authentication.authenticatedEmail()
        if (actor == null || HmsRole.SYSTEM !in authentication.roles(actor)) {
            throw CommandRejectedException("La fermeture automatique est réservée à une exécution interne")
        }
        val previous = repository.transaction {
            val current = repository.findHike(request.hikeId) ?: return@transaction null
            if (current.state !in setOf(HikeState.OPEN, HikeState.FULL) ||
                clock.instant().isBefore(current.registrationDeadline.toInstant())
            ) return@transaction null
            repository.saveHike(current.copy(state = HikeState.CLOSED, changedBy = actor))
            current
        } ?: return
        events.publish(HmsEvent("hike", previous.id.toString(), previous.state.name, HikeState.CLOSED.name, actor))
    }
}
