package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.application.dtos.MembershipStatus
import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.EmergencyContact
import ca.uottawa.seg3102.carhms.application.dtos.queries.HikerDetails
import ca.uottawa.seg3102.carhms.application.dtos.results.HikeSummary
import ca.uottawa.seg3102.carhms.application.dtos.results.TrailSummary
import ca.uottawa.seg3102.carhms.application.usecases.GeoPoint
import ca.uottawa.seg3102.carhms.application.usecases.HikeListing
import ca.uottawa.seg3102.carhms.application.usecases.HikeState
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

internal class InvalidPayload(message: String) : RuntimeException(message)

internal fun String.requiredText(field: String, maxLength: Int): String =
    trim().takeIf { it.isNotEmpty() && it.length <= maxLength }
        ?: throw InvalidPayload("Champ invalide : $field")

internal data class ProfileBody(
    val name: String,
    val phoneNumber: String,
    val homeAddress: String,
    val dateOfBirth: LocalDate,
    val emergencyContact: EmergencyContact,
    val skillLevel: SkillLevel,
) {
    fun details() = HikerDetails(
        name.requiredText("nom", 120), phoneNumber.requiredText("téléphone", 40),
        homeAddress.requiredText("adresse", 300), dateOfBirth,
        EmergencyContact(emergencyContact.name.requiredText("contact d’urgence", 120),
            emergencyContact.phoneNumber.requiredText("téléphone d’urgence", 40)), skillLevel,
    )
}

internal data class HikerRegistrationBody(
    val email: String,
    val password: String,
    val invitationCode: String,
    val details: ProfileBody,
    val liabilityWaiverAccepted: Boolean,
    val legalGuardianName: String? = null,
)

internal data class NewHikeBody(
    val title: String,
    val description: String,
    val trailId: String,
    val startsAt: OffsetDateTime,
    val expectedDuration: Duration,
    val registrationDeadline: OffsetDateTime,
    val capacity: Int,
    val meetingPoint: MeetingPointBody? = null,
)

internal data class MeetingPointBody(val latitude: Double, val longitude: Double) {
    fun point(): GeoPoint {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) throw InvalidPayload("Coordonnées géographiques invalides")
        return GeoPoint(latitude, longitude)
    }
}

internal data class CancelHikeBody(val reason: String)
internal data class MembershipBody(val membershipStatus: MembershipStatus)
internal data class CertificationBody(
    val certificateNumber: String,
    val issuedOn: LocalDate,
    val expiresOn: LocalDate,
    val organizerLevel: TrailDifficulty,
)

internal data class PublicHike(
    val hikeId: UUID,
    val title: String,
    val description: String,
    val trail: TrailSummary,
    val organizerName: String,
    val organizerLevel: TrailDifficulty?,
    val startsAt: OffsetDateTime,
    val expectedDuration: Duration,
    val registrationDeadline: OffsetDateTime,
    val capacity: Int,
    val remainingPlaces: Int,
    val matchesHikerSkillLevel: Boolean?,
) {
    constructor(hike: HikeSummary) : this(
        hike.hikeId, hike.title, hike.description, hike.trail, hike.organizer.name, hike.organizer.organizerLevel,
        hike.startsAt, hike.expectedDuration, hike.registrationDeadline, hike.capacity, hike.remainingPlaces,
        hike.matchesHikerSkillLevel,
    )
}

internal data class MemberHike(
    val hikeId: UUID,
    val title: String,
    val description: String,
    val trail: TrailSummary,
    val organizerName: String,
    val startsAt: OffsetDateTime,
    val expectedDuration: Duration,
    val registrationDeadline: OffsetDateTime,
    val capacity: Int,
    val remainingPlaces: Int,
    val state: HikeState,
    val myRegistration: RegistrationStatus?,
    val canRegister: Boolean,
    val canCancel: Boolean,
) {
    constructor(result: HikeListing) : this(
        result.hike.id, result.hike.title, result.hike.description, result.trail, result.organizerName,
        result.hike.startsAt, result.hike.expectedDuration, result.hike.registrationDeadline, result.hike.capacity,
        result.remainingPlaces, result.hike.state, result.myRegistration, result.canRegister, result.canCancel,
    )
}
