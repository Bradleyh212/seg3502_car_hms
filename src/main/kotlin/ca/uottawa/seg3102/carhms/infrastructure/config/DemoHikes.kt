package ca.uottawa.seg3102.carhms.infrastructure.config

import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.results.OrganizerCertificationDetails
import ca.uottawa.seg3102.carhms.application.usecases.CAR_HMS_BUSINESS_ZONE
import ca.uottawa.seg3102.carhms.application.usecases.GeoPoint
import ca.uottawa.seg3102.carhms.application.usecases.HikeRecord
import ca.uottawa.seg3102.carhms.application.usecases.HmsRepository
import ca.uottawa.seg3102.carhms.application.usecases.TrailRecord
import ca.uottawa.seg3102.carhms.infrastructure.persistence.NccTrailReplica
import org.slf4j.LoggerFactory
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.context.annotation.Profile
import org.springframework.core.annotation.Order
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID

internal data class DemoTrail(val trail: TrailRecord, val point: GeoPoint) {
    fun isEligible(date: LocalDate, certification: OrganizerCertificationDetails): Boolean =
        date in certification.issuedOn..certification.expiresOn && trail.isInCapitalRegion &&
            trail.allowsHiking && trail.openOn(date) &&
            trail.difficulty?.let { it <= certification.organizerLevel } == true
}

@Component
@Profile("demo & !prod & !production")
internal class DemoTrailCatalog(private val repository: HmsRepository, private val replica: NccTrailReplica) {
    fun trails(): List<DemoTrail> {
        val geometry = replica.activeHikingGeometries()
        if (geometry.isEmpty()) return emptyList()
        return repository.trails().mapNotNull { trail ->
            geometry[trail.id]?.lines?.firstOrNull()?.firstOrNull()?.let { DemoTrail(trail, it) }
        }
    }
}

@Component
@Profile("demo & !prod & !production")
@Order(20)
internal class DemoHikes(
    private val repository: HmsRepository,
    private val jdbc: JdbcTemplate,
    private val replica: NccTrailReplica,
    private val catalog: DemoTrailCatalog,
    private val clock: Clock,
) : ApplicationRunner {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun run(args: ApplicationArguments) = initialize()

    fun initialize() {
        val retained = repository.transaction { legacyTrails.mapNotNull(::retireLegacyTrail) }
        if (retained.isNotEmpty()) {
            logger.warn("Anciennes données démo conservées car utilisées ou modifiées : {}.", retained.joinToString())
        }
        seedFromSnapshot()
    }

    fun seedFromSnapshot() {
        val created = repository.transaction {
            replica.lockSnapshot()
            repository.findHiker(DEMO_ORGANIZER)?.organizerCertification?.let(::seed) ?: 0
        }
        logger.info("{} randonnée(s) CCN de démonstration ajoutée(s).", created)
    }

    private fun seed(certificate: OrganizerCertificationDetails): Int {
        val today = LocalDate.now(clock.withZone(CAR_HMS_BUSINESS_ZONE))
        val plannedIds = slots.indices.map { demoHikeId("cairn-ncc-demo-hike-${it + 1}") }
        val existing = plannedIds.mapNotNull(repository::findHike)
        if (existing.size == slots.size) return 0
        val slotIdsAlreadyUsed = existing.mapTo(mutableSetOf()) { it.id }
        val usedTrails = existing.mapTo(mutableSetOf()) { it.trailId }
        val usedDates = existing.mapTo(mutableSetOf()) { it.startsAt.atZoneSameInstant(CAR_HMS_BUSINESS_ZONE).toLocalDate() }
        val dates = (2L..14L).map(today::plusDays)
        val trails = catalog.trails()
        var created = 0
        slots.forEachIndexed { index, slot ->
            val id = plannedIds[index]
            if (id in slotIdsAlreadyUsed) return@forEachIndexed
            val preferred = today.plusDays(slot.days)
            val orderedDates = dates.sortedWith(compareBy({ it in usedDates }, { it != preferred }, { it }))
            val trailOrder = compareBy<DemoTrail>(
                { it.trail.id in usedTrails },
                { it.trail.difficulty != slot.difficulty },
                { it.trail.name },
                { it.trail.id },
            )
            val (date, trail) = orderedDates.firstNotNullOfOrNull { date ->
                trails.asSequence().filter { it.isEligible(date, certificate) }
                    .minWithOrNull(trailOrder)?.let { date to it }
            } ?: return@forEachIndexed
            val startsAt = ZonedDateTime.of(date, slot.time, CAR_HMS_BUSINESS_ZONE)
            repository.saveHike(HikeRecord(
                id, "Sortie guidée · ${trail.trail.name}".take(160), "Randonnée de démonstration sur un sentier de la CCN.",
                trail.trail.id, DEMO_ORGANIZER, startsAt.toOffsetDateTime(), Duration.ofHours(2),
                startsAt.minusDays(1).toOffsetDateTime(), slot.capacity, changedBy = DEMO_ORGANIZER, meetingPoint = trail.point,
            ))
            usedTrails += trail.trail.id
            usedDates += date
            created++
        }
        return created
    }

    private fun retireLegacyTrail(legacy: LegacyTrail): String? {
        // The filter identifies the original generated trail. Disable further use if historical hikes must be kept.
        val matched = jdbc.update(
            """update trails set allows_hiking = false where id = ? and source = 'démonstration'
                 and name = ? and start_location = ? and difficulty = ? and geometry is null""",
            legacy.id, legacy.name, legacy.start, legacy.difficulty.name,
        )
        if (matched == 0) return null

        val id = demoHikeId("carhms-demo-${legacy.id}")
        val pristine = jdbc.queryForList(
            """select id from hikes
               where id = ? and trail_id = ? and organizer_email = ? and changed_by = ?
                 and title = ? and description = 'Sortie guidée de démonstration.' and state = 'OPEN'
                 and capacity = 1 and duration_seconds = 7200 and duration_nanos = 0
                 and cancellation_reason is null and meeting_latitude is null
               for update""",
            UUID::class.java, id, legacy.id, DEMO_ORGANIZER, DEMO_ORGANIZER, legacy.title,
        ).isNotEmpty()
        if (pristine && jdbc.queryForObject(
                """select not exists (select 1 from hike_registrations where hike_id = ?)
                     and not exists (select 1 from notification_outbox where dedup_key like ?)
                     and (select count(*) from hike_transitions where hike_id = ?) = 1
                     and exists (select 1 from hike_transitions where hike_id = ? and previous_state is null
                        and new_state = 'OPEN' and actor_email = ? and reason is null)""",
                Boolean::class.javaObjectType, id, "%:$id:%", id, id, DEMO_ORGANIZER,
            ) == true
        ) {
            jdbc.update("delete from hike_transitions where hike_id = ?", id)
            jdbc.update("delete from hikes where id = ?", id)
        }
        val removed = jdbc.update(
            "delete from trails where id = ? and not exists (select 1 from hikes where trail_id = ?)",
            legacy.id, legacy.id,
        )
        return legacy.id.takeIf { removed == 0 }
    }

    private data class Slot(val days: Long, val time: LocalTime, val difficulty: TrailDifficulty, val capacity: Int)
    private data class LegacyTrail(val id: String, val name: String, val start: String, val difficulty: TrailDifficulty, val title: String)

    private companion object {
        val slots = listOf(
            Slot(3, LocalTime.of(10, 0), TrailDifficulty.EASY, 1),
            Slot(4, LocalTime.of(9, 30), TrailDifficulty.MODERATE, 6),
            Slot(5, LocalTime.of(10, 0), TrailDifficulty.DIFFICULT, 8),
            Slot(7, LocalTime.of(13, 0), TrailDifficulty.EASY, 10),
            Slot(9, LocalTime.of(10, 0), TrailDifficulty.MODERATE, 12),
            Slot(12, LocalTime.of(9, 30), TrailDifficulty.DIFFICULT, 6),
        )
        val legacyTrails = listOf(
            LegacyTrail("DEMO-FORET", "Boucle de la forêt", "Stationnement fictif A", TrailDifficulty.EASY, "Randonnée en forêt"),
            LegacyTrail("DEMO-RIVIERE", "Le long de la rivière", "Stationnement fictif B", TrailDifficulty.MODERATE, "Sortie au bord de la rivière"),
        )
        fun demoHikeId(key: String): UUID = UUID.nameUUIDFromBytes(key.toByteArray(Charsets.UTF_8))
    }
}
