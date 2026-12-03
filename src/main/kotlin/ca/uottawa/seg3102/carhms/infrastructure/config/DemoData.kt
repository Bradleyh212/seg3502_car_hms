package ca.uottawa.seg3102.carhms.infrastructure.config

import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.EmergencyContact
import ca.uottawa.seg3102.carhms.application.dtos.queries.HikerDetails
import ca.uottawa.seg3102.carhms.application.dtos.results.OrganizerCertificationDetails
import ca.uottawa.seg3102.carhms.application.usecases.HikerRecord
import ca.uottawa.seg3102.carhms.application.usecases.HmsRepository
import ca.uottawa.seg3102.carhms.application.usecases.InvitationRecord
import jakarta.persistence.EntityManager
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.core.annotation.Order
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.ZonedDateTime

internal const val DEMO_ORGANIZER = "organisateur@cairn.example"

@Component
@Order(0)
@Profile("demo & !prod & !production")
internal class DemoData(
    private val repository: HmsRepository,
    private val jdbc: JdbcTemplate,
    private val entities: EntityManager,
    private val passwordEncoder: PasswordEncoder,
    private val clock: Clock,
    @param:Value("\${CAR_HMS_DEMO_PASSWORD:}") private val password: String,
) : ApplicationRunner {
    override fun run(args: ApplicationArguments) {
        require(password.length >= 12 && password.toByteArray(Charsets.UTF_8).size <= 72) {
            "Le profil demo exige CAR_HMS_DEMO_PASSWORD (12 caractères minimum, 72 octets maximum)"
        }
        val now = ZonedDateTime.now(clock)
        val today = now.toLocalDate()
        val organizer = DEMO_ORGANIZER
        val admin = "admin@cairn.example"
        val certificate = OrganizerCertificationDetails("DEMO-2026", today.minusYears(1), today.plusYears(5), TrailDifficulty.DIFFICULT)
        repository.transaction {
            if (saveAccount(admin, "Camille Roy", now)) {
                entities.flush()
                jdbc.update("insert into administrators (email) values (?)", admin)
            }
            saveAccount(organizer, "Jo Lévesque", now, certificate)
            saveAccount("randonneur@cairn.example", "Alex Martin", now)
            listOf("CAIRN-DEMO-001", "CAIRN-DEMO-002", "CAIRN-DEMO-003").forEach { code ->
                if (repository.findInvitation(code) == null) repository.saveInvitation(InvitationRecord(code))
            }
        }
    }

    private fun saveAccount(email: String, name: String, now: ZonedDateTime, certificate: OrganizerCertificationDetails? = null): Boolean {
        if (repository.findHiker(email) != null) return false
        val details = HikerDetails(
            name, "613-555-0101", "100, rue Fictive, Ottawa", now.toLocalDate().minusYears(30),
            EmergencyContact("Contact fictif", "613-555-0102"), SkillLevel.INTERMEDIATE,
        )
        repository.saveHiker(HikerRecord(email, details, organizerCertification = certificate))
        repository.saveCredential(email, passwordEncoder.encode(password))
        return true
    }
}
