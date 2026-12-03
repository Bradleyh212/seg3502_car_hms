package ca.uottawa.seg3102.carhms.infrastructure.scheduling

import ca.uottawa.seg3102.carhms.application.dtos.queries.CloseHikeRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.SendHikeReminderRequest
import ca.uottawa.seg3102.carhms.application.usecases.CAR_HMS_BUSINESS_ZONE
import ca.uottawa.seg3102.carhms.application.usecases.CloseHike
import ca.uottawa.seg3102.carhms.application.usecases.SendHikeReminder
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.ZoneOffset
import java.util.UUID

@Configuration(proxyBeanMethods = false)
@EnableScheduling
internal class SchedulingConfiguration

internal data class SchedulerRun(val processed: Int, val failed: Int)

@Component
internal class HikeScheduler(
    private val jdbc: JdbcTemplate,
    private val close: CloseHike,
    private val remind: SendHikeReminder,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun closeDue(): SchedulerRun {
        val ids = jdbc.query(
            """select id from hikes where state in ('OPEN', 'FULL') and registration_deadline <= ?
               order by registration_deadline, id""",
            { row, _ -> row.getObject(1, UUID::class.java) }, clock.instant().atOffset(ZoneOffset.UTC),
        )
        return run(ids) { close.closeHike(CloseHikeRequest(it)) }
    }

    fun remindDue(): SchedulerRun {
        val day = clock.instant().atZone(CAR_HMS_BUSINESS_ZONE).toLocalDate().plusDays(1)
        val start = day.atStartOfDay(CAR_HMS_BUSINESS_ZONE).toOffsetDateTime()
        val end = day.plusDays(1).atStartOfDay(CAR_HMS_BUSINESS_ZONE).toOffsetDateTime()
        val ids = jdbc.query(
            """select h.id from hikes h
               where h.state <> 'CANCELLED' and h.starts_at >= ? and h.starts_at < ? and exists (
                 select 1 from hike_registrations r where r.hike_id = h.id and r.status = 'CONFIRMED'
                   and not exists (
                     select 1 from notification_outbox n where n.dedup_key =
                       concat('reminder:', h.id, ':', ?, ':', r.hiker_email)
                   )
               ) order by h.starts_at, h.id""",
            { row, _ -> row.getObject(1, UUID::class.java) }, start, end, day.toString(),
        )
        return run(ids) { remind.sendHikeReminder(SendHikeReminderRequest(it)) }
    }

    private fun run(ids: List<UUID>, command: (UUID) -> Unit): SchedulerRun {
        val previous = SecurityContextHolder.getContext()
        val context = SecurityContextHolder.createEmptyContext().apply {
            authentication = UsernamePasswordAuthenticationToken.authenticated(
                "system@cairn.invalid", null, listOf(SimpleGrantedAuthority("ROLE_SYSTEM")),
            )
        }
        SecurityContextHolder.setContext(context)
        var failed = 0
        try {
            ids.forEach { id ->
                try { command(id) } catch (error: Exception) {
                    failed++
                    log.warn("Échec d’une opération planifiée ({})", error.javaClass.simpleName)
                }
            }
        } finally {
            SecurityContextHolder.setContext(previous)
        }
        return SchedulerRun(ids.size - failed, failed)
    }
}

@Component
@ConditionalOnProperty(name = ["CAR_HMS_SCHEDULER_ENABLED"], havingValue = "true")
internal class AutomaticHikes(private val scheduler: HikeScheduler) {
    @Scheduled(fixedDelayString = "\${CAR_HMS_SCHEDULER_INTERVAL:PT1M}")
    fun tick() {
        scheduler.closeDue()
        scheduler.remindDue()
    }
}
