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
    private val clock: Clock = Clock.system(CAR_HMS_BUSINESS_ZONE),
) : SendHikeReminder {
    override fun sendHikeReminder(request: SendHikeReminderRequest) {
        val actor = authentication.authenticatedEmail()
        if (actor == null || HmsRole.SYSTEM !in authentication.roles(actor)) {
            throw CommandRejectedException("L’envoi automatique est réservé à une exécution interne")
        }
        val hike = repository.findHike(request.hikeId) ?: throw CommandRejectedException("Randonnée introuvable")
        if (hike.state == HikeState.CANCELLED) return
        val today = clock.instant().atZone(CAR_HMS_BUSINESS_ZONE).toLocalDate()
        val localStart = hike.startsAt.atZoneSameInstant(CAR_HMS_BUSINESS_ZONE)
        val hikeDate = localStart.toLocalDate()
        if (ChronoUnit.DAYS.between(today, hikeDate) != 1L) return
        val trail = repository.findTrail(hike.trailId) ?: throw CommandRejectedException("Sentier introuvable")
        val forecast = weather.forecast(trail.id, hikeDate, hike.meetingPoint)
        val warning = forecast?.takeIf { listOf("pluie", "neige", "orage", "rafales").any { hazard -> it.contains(hazard, ignoreCase = true) } }
            ?.let { " Avertissement météo : $it." }.orEmpty()
        val departure = hike.meetingPoint?.let { "${it.latitude}, ${it.longitude}" }
            ?: trail.startLocation.ifBlank { "non précisé" }
        val body = "Randonnée le $hikeDate à ${localStart.toLocalTime()}, sentier ${trail.name}, départ : $departure.$warning"
        repository.transaction {
            val current = repository.findHike(hike.id)
            if (current == null || current.state == HikeState.CANCELLED || current.startsAt != hike.startsAt) {
                return@transaction
            }
            repository.registrationsForHike(hike.id)
                .filter { it.status == RegistrationStatus.CONFIRMED }
                .forEach {
                    email.enqueue("reminder:${hike.id}:$hikeDate:${it.hikerEmail}", it.hikerEmail, "Rappel de randonnée", body)
                }
        }
    }
}
