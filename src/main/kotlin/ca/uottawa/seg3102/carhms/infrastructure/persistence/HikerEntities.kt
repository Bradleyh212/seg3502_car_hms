package ca.uottawa.seg3102.carhms.infrastructure.persistence

import ca.uottawa.seg3102.carhms.application.dtos.MembershipStatus
import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.EmergencyContact
import ca.uottawa.seg3102.carhms.application.dtos.queries.HikerDetails
import ca.uottawa.seg3102.carhms.application.dtos.results.OrganizerCertificationDetails
import ca.uottawa.seg3102.carhms.application.usecases.HikerRecord
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDate

@Entity
@Table(name = "hikers")
internal class HikerEntity(
    @Id var email: String,
    var name: String,
    var phoneNumber: String,
    var homeAddress: String,
    var dateOfBirth: LocalDate,
    var emergencyName: String,
    var emergencyPhone: String,
    @Enumerated(EnumType.STRING) var skillLevel: SkillLevel,
    @Enumerated(EnumType.STRING) var membershipStatus: MembershipStatus,
    var legalGuardianName: String?,
    var certificateNumber: String?,
    var certificateIssuedOn: LocalDate?,
    var certificateExpiresOn: LocalDate?,
    @Enumerated(EnumType.STRING) var organizerLevel: TrailDifficulty?,
) {
    constructor(hiker: HikerRecord) : this(
        hiker.email.lowercase(),
        hiker.details.name,
        hiker.details.phoneNumber,
        hiker.details.homeAddress,
        hiker.details.dateOfBirth,
        hiker.details.emergencyContact.name,
        hiker.details.emergencyContact.phoneNumber,
        hiker.details.skillLevel,
        hiker.membershipStatus,
        hiker.legalGuardianName,
        hiker.organizerCertification?.certificateNumber,
        hiker.organizerCertification?.issuedOn,
        hiker.organizerCertification?.expiresOn,
        hiker.organizerCertification?.organizerLevel,
    )

    fun toRecord() = HikerRecord(
        email,
        HikerDetails(name, phoneNumber, homeAddress, dateOfBirth, EmergencyContact(emergencyName, emergencyPhone), skillLevel),
        membershipStatus,
        legalGuardianName,
        certificateNumber?.let {
            OrganizerCertificationDetails(
                it, requireNotNull(certificateIssuedOn), requireNotNull(certificateExpiresOn), requireNotNull(organizerLevel),
            )
        },
    )
}

@Entity
@Table(name = "credentials")
internal class CredentialEntity(@Id var email: String, var passwordHash: String)

@Entity
@Table(name = "invitations")
internal class InvitationEntity(@Id var code: String, var consumedBy: String?)
