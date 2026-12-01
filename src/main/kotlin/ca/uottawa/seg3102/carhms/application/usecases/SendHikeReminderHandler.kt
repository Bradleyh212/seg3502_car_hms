package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.queries.SendHikeReminderRequest
import java.time.Clock
import java.time.temporal.ChronoUnit

class SendHikeReminderHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
    private val email: HmsEmailGateway,
    private val weather: HmsWeatherGateway,
    private val clock: Clock = Clock.systemDefaultZone(),
) : SendHikeReminder {
    override fun sendHikeReminder(request: SendHikeReminderRequest) {
        val actor = authentication.authenticatedEmail()
        if (actor == null || HmsRole.SYSTEM !in authentication.roles(actor)) {
            throw CommandRejectedException("L’envoi automatique est réservé à une exécution interne")
        }
        val hike = repository.findHike(request.hikeId) ?: throw CommandRejectedException("Randonnée introuvable")
        if (hike.state == HikeState.CANCELLED) return
        val today = clock.instant().atZone(clock.zone).toLocalDate()
        if (ChronoUnit.DAYS.between(today, hike.startsAt.toLocalDate()) != 1L) return
        val trail = repository.findTrail(hike.trailId) ?: throw CommandRejectedException("Sentier introuvable")
        val forecast = weather.forecast(trail.id, hike.startsAt.toLocalDate())
        val warning = forecast?.takeIf { it.contains("pluie", true) || it.contains("neige", true) }
            ?.let { " Avertissement météo : $it." }.orEmpty()
        val body = "Randonnée le ${hike.startsAt.toLocalDate()} à ${hike.startsAt.toLocalTime()}, sentier ${trail.name}, départ : ${trail.startLocation}.$warning"
        repository.registrationsForHike(hike.id)
            .filter { it.status == RegistrationStatus.CONFIRMED }
            .forEach { email.send(it.hikerEmail, "Rappel de randonnée", body) }
    }
}
