package ca.uottawa.seg3102.carhms.infrastructure.services

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.Clock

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
