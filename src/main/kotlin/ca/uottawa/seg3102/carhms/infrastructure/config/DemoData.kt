package ca.uottawa.seg3102.carhms.infrastructure.config

import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.EmergencyContact
import ca.uottawa.seg3102.carhms.application.dtos.queries.HikerDetails
import ca.uottawa.seg3102.carhms.application.dtos.results.OrganizerCertificationDetails
import ca.uottawa.seg3102.carhms.application.usecases.HikeRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikerRecord
import ca.uottawa.seg3102.carhms.application.usecases.HmsRepository
import ca.uottawa.seg3102.carhms.application.usecases.InvitationRecord
import jakarta.persistence.EntityManager
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import java.util.UUID

@Component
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
        val organizer = "organisateur@cairn.example"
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
            jdbc.update(
                """insert into trails
                   (id, name, difficulty, start_location, in_capital_region, allows_hiking, season_opens, season_closes, source)
                   values ('DEMO-FORET', 'Boucle de la forêt', 'EASY', 'Stationnement fictif A', true, true, ?, ?, 'démonstration'),
                          ('DEMO-RIVIERE', 'Le long de la rivière', 'MODERATE', 'Stationnement fictif B', true, true, ?, ?, 'démonstration')
                   on conflict (id) do nothing""",
                today.minusYears(1), today.plusYears(5), today.minusYears(1), today.plusYears(5),
            )
            listOf("DEMO-FORET" to "Randonnée en forêt", "DEMO-RIVIERE" to "Sortie au bord de la rivière")
                .forEachIndexed { index, (trailId, title) ->
                    val startsAt = now.plusDays(4L + index).withHour(10).withMinute(0).withSecond(0).withNano(0)
                    val id = UUID.nameUUIDFromBytes("carhms-demo-$trailId".toByteArray(Charsets.UTF_8))
                    if (repository.findHike(id) == null) {
                        repository.saveHike(HikeRecord(
                            id, title, "Sortie guidée de démonstration.", trailId, organizer,
                            startsAt.toOffsetDateTime(), Duration.ofHours(2), startsAt.minusDays(1).toOffsetDateTime(), 1,
                            changedBy = organizer,
                        ))
                    }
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
