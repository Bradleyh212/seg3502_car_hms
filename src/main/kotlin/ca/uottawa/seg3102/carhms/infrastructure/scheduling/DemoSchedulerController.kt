package ca.uottawa.seg3102.carhms.infrastructure.scheduling

import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.usecases.CAR_HMS_BUSINESS_ZONE
import ca.uottawa.seg3102.carhms.application.usecases.CommandRejectedException
import ca.uottawa.seg3102.carhms.application.usecases.HikeRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikeRegistrationRecord
import ca.uottawa.seg3102.carhms.application.usecases.HmsRepository
import ca.uottawa.seg3102.carhms.infrastructure.config.DEMO_ORGANIZER
import ca.uottawa.seg3102.carhms.infrastructure.config.DemoTrailCatalog
import ca.uottawa.seg3102.carhms.infrastructure.services.OpenMeteoWeather
import org.springframework.context.annotation.Profile
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Clock
import java.time.Duration
import java.util.UUID

@RestController
@Profile("demo & !prod & !production")
@RequestMapping("/api/admin/demo/scheduler")
internal class DemoSchedulerController(
    private val scheduler: HikeScheduler,
    private val weather: OpenMeteoWeather,
    private val repository: HmsRepository,
    private val clock: Clock,
    private val catalog: DemoTrailCatalog,
) {
    @GetMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun available() = Unit

    @PostMapping("/close")
    fun close() = scheduler.closeDue()

    @PostMapping("/remind")
    fun remind(@RequestParam(defaultValue = "false") outage: Boolean) =
        if (outage) weather.withoutProvider(scheduler::remindDue) else scheduler.remindDue()

    @PostMapping("/fixtures")
    fun prepare(): Map<String, UUID> {
        val now = clock.instant().atZone(CAR_HMS_BUSINESS_ZONE).toOffsetDateTime()
        val hiker = "randonneur@cairn.example"
        return repository.transaction {
            val certification = repository.findHiker(DEMO_ORGANIZER)?.organizerCertification
            val trail = certification?.let { certificate ->
                catalog.trails().firstOrNull {
                    it.isEligible(now.plusDays(1).toLocalDate(), certificate) &&
                        it.isEligible(now.plusDays(2).toLocalDate(), certificate)
                }
            } ?: throw CommandRejectedException("Aucun sentier CCN admissible. Actualisez les sentiers pour préparer la démonstration.")
            val closing = HikeRecord(UUID.randomUUID(), "Démo · Fermeture", "Échéance dépassée", trail.trail.id, DEMO_ORGANIZER,
                now.plusDays(2), Duration.ofHours(2), now.minusMinutes(1), 6, changedBy = DEMO_ORGANIZER, meetingPoint = trail.point)
            val reminder = HikeRecord(UUID.randomUUID(), "Démo · Rappel", "Randonnée demain", trail.trail.id, DEMO_ORGANIZER,
                now.plusDays(1), Duration.ofHours(2), now.plusHours(1), 6, changedBy = DEMO_ORGANIZER, meetingPoint = trail.point)
            repository.saveHike(closing)
            repository.saveHike(reminder)
            repository.saveRegistration(HikeRegistrationRecord(reminder.id, hiker, now, RegistrationStatus.CONFIRMED))
            mapOf("closing" to closing.id, "reminder" to reminder.id)
        }
    }
}
