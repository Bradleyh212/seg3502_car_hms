package ca.uottawa.seg3102.carhms.infrastructure.services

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
