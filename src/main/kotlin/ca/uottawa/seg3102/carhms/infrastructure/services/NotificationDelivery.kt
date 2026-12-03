package ca.uottawa.seg3102.carhms.infrastructure.services

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock

internal class NotificationDelivery(
    private val queue: NotificationOutbox,
    private val clock: Clock,
    private val send: (QueuedNotification) -> Unit,
) {
    fun deliverBatch() {
        repeat(20) {
            val message = queue.claim(clock.instant()) ?: return
            try {
                send(message)
            } catch (error: Exception) {
                queue.retry(message, clock.instant(), error.javaClass.simpleName)
                return@repeat
            }
            queue.sent(message, clock.instant())
        }
    }
}

@Component
@ConditionalOnProperty(name = ["CAR_HMS_MAIL_DELIVERY_ENABLED"], havingValue = "true")
internal class SmtpDelivery(
    queue: NotificationOutbox,
    clock: Clock,
    sender: JavaMailSender,
    @Value("\${CAR_HMS_MAIL_FROM:cairn@example.test}") fromAddress: String,
) {
    private val worker = NotificationDelivery(queue, clock) { message ->
        sender.send(SimpleMailMessage().apply {
            from = fromAddress
            setTo(message.recipient)
            subject = message.subject
            text = message.body
        })
    }

    @Scheduled(fixedDelayString = "\${CAR_HMS_MAIL_INTERVAL:PT15S}")
    fun drain() = worker.deliverBatch()
}
