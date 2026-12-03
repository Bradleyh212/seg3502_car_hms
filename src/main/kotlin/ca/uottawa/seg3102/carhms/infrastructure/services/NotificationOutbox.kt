package ca.uottawa.seg3102.carhms.infrastructure.services

import ca.uottawa.seg3102.carhms.application.usecases.HmsEmailGateway
import org.springframework.context.annotation.Primary
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

internal data class QueuedNotification(
    val id: Long, val recipient: String, val subject: String, val body: String, val attempt: Int, val lease: UUID,
)

@Component
@Primary
internal class NotificationOutbox(private val jdbc: JdbcTemplate) : HmsEmailGateway {
    override fun send(recipient: String, subject: String, body: String) =
        enqueue(UUID.randomUUID().toString(), recipient, subject, body)

    override fun enqueue(key: String, recipient: String, subject: String, body: String) {
        jdbc.update(
            """insert into notification_outbox (dedup_key, recipient, subject, body)
               values (?, ?, ?, ?) on conflict (dedup_key) do nothing""",
            key, recipient, subject, body,
        )
    }

    fun claim(now: Instant): QueuedNotification? {
        val time = now.atOffset(ZoneOffset.UTC)
        jdbc.update(
            """update notification_outbox set status = 'FAILED', lease_token = null, last_error = 'LeaseExpired'
               where status = 'SENDING' and attempts >= ? and available_at <= ?""",
            MAX_ATTEMPTS, time,
        )
        val lease = UUID.randomUUID()
        return jdbc.query(
            """update notification_outbox as message set status = 'SENDING', attempts = message.attempts + 1,
                 lease_token = ?, available_at = ?, last_attempt_at = ?
               where message.id = (
                 select id from notification_outbox
                 where status in ('PENDING', 'RETRY', 'SENDING') and available_at <= ? and attempts < ?
                 order by available_at, id limit 1 for update skip locked
               )
               returning id, recipient, subject, body, attempts""",
            { row, _ -> QueuedNotification(row.getLong(1), row.getString(2), row.getString(3), row.getString(4), row.getInt(5), lease) },
            lease, now.plusSeconds(120).atOffset(ZoneOffset.UTC), time, time, MAX_ATTEMPTS,
        ).firstOrNull()
    }

    fun sent(message: QueuedNotification, now: Instant) {
        jdbc.update(
            """update notification_outbox set status = 'SENT', lease_token = null, sent_at = ?, last_error = null
               where id = ? and status = 'SENDING' and lease_token = ?""",
            now.atOffset(ZoneOffset.UTC), message.id, message.lease,
        )
    }

    fun retry(message: QueuedNotification, now: Instant, category: String) {
        val status = if (message.attempt >= MAX_ATTEMPTS) "FAILED" else "RETRY"
        val backoff = (30L shl (message.attempt - 1)).coerceAtMost(900)
        jdbc.update(
            """update notification_outbox set status = ?, lease_token = null, available_at = ?, last_error = ?
               where id = ? and status = 'SENDING' and lease_token = ?""",
            status, now.plusSeconds(backoff).atOffset(ZoneOffset.UTC), category, message.id, message.lease,
        )
    }

    private companion object { const val MAX_ATTEMPTS = 6 }
}
