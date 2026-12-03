package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.MembershipStatus
import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.queries.HikerDetails
import ca.uottawa.seg3102.carhms.application.dtos.results.OrganizerCertificationDetails
import java.time.OffsetDateTime
import java.util.UUID

enum class HikeState { OPEN, FULL, CLOSED, CANCELLED }

enum class HmsRole { HIKER, ORGANIZER, ADMINISTRATOR, SYSTEM }

data class HikerRecord(
    val email: String,
    val details: HikerDetails,
    val membershipStatus: MembershipStatus = MembershipStatus.ACTIVE,
    val legalGuardianName: String? = null,
    val organizerCertification: OrganizerCertificationDetails? = null,
)

data class TrailRecord(
    val id: String,
    val name: String,
    val difficulty: ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty?,
    val startLocation: String,
    val isInCapitalRegion: Boolean = true,
    val allowsHiking: Boolean = true,
    val seasonOpens: java.time.LocalDate? = java.time.LocalDate.of(2027, 4, 1),
    val seasonCloses: java.time.LocalDate? = java.time.LocalDate.of(2027, 11, 1),
    val publishedSeason: String? = null,
    val surface: String? = null,
    val sector: String? = null,
    val zone: String? = null,
    val parkingAvailable: Boolean? = null,
) {
    fun openOn(date: java.time.LocalDate): Boolean {
        val opens = seasonOpens
        val closes = seasonCloses
        return if (opens != null && closes != null) date in opens..closes
        else publishedSeason == "Year-Round / Toute l'année"
    }
}

data class HikeRecord(
    val id: UUID,
    val title: String,
    val description: String,
    val trailId: String,
    val organizerEmail: String,
    val startsAt: OffsetDateTime,
    val expectedDuration: java.time.Duration,
    val registrationDeadline: OffsetDateTime,
    val capacity: Int,
    val state: HikeState = HikeState.OPEN,
    val cancellationReason: String? = null,
    val changedBy: String? = null,
    val meetingPoint: GeoPoint? = null,
)

data class HikeRegistrationRecord(
    val hikeId: UUID,
    val hikerEmail: String,
    val registeredAt: OffsetDateTime,
    val status: RegistrationStatus,
    val changedBy: String? = null,
)

data class InvitationRecord(val code: String, val consumedBy: String? = null)

data class HmsEvent(
    val entity: String,
    val entityId: String,
    val previousState: String?,
    val newState: String,
    val actorEmail: String,
    val reason: String? = null,
)

/** Storage boundary used by the commands; a persistent adapter can replace the test repository. */
interface HmsRepository {
    fun findHiker(email: String): HikerRecord?
    fun saveHiker(hiker: HikerRecord)
    fun findCredential(email: String): String?
    fun saveCredential(email: String, passwordHash: String)
    fun findInvitation(code: String): InvitationRecord?
    fun saveInvitation(invitation: InvitationRecord)
    fun consumeInvitation(code: String, email: String)

    fun findTrail(id: String): TrailRecord?
    fun findTrailByName(name: String): TrailRecord?
    fun trails(): List<TrailRecord>
    fun findHike(id: UUID): HikeRecord?
    fun hikes(): List<HikeRecord>
    fun saveHike(hike: HikeRecord)
    /** Oldest first, with stable ordering for equal timestamps. */
    fun registrationsForHike(hikeId: UUID): List<HikeRegistrationRecord>
    fun registrationsForHiker(email: String): List<HikeRegistrationRecord>
    fun findRegistration(hikeId: UUID, email: String): HikeRegistrationRecord?
    fun saveRegistration(registration: HikeRegistrationRecord)

    fun <T> transaction(action: () -> T): T
}

interface HmsAuthentication {
    fun authenticatedEmail(): String?
    fun roles(email: String): Set<HmsRole>
    fun preparePassword(email: String, password: String): String
}

interface HmsEmailGateway {
    fun send(recipient: String, subject: String, body: String)
    fun enqueue(key: String, recipient: String, subject: String, body: String) = send(recipient, subject, body)
}

interface HmsWeatherGateway {
    /** Returns a short forecast description, or null when the external service is unavailable. */
    fun forecast(trailId: String, date: java.time.LocalDate): String?
    fun forecast(trailId: String, date: java.time.LocalDate, location: GeoPoint?): String? = forecast(trailId, date)
}

interface HmsEventPublisher {
    fun publish(event: HmsEvent)
}

open class CommandRejectedException(message: String) : IllegalArgumentException(message)
