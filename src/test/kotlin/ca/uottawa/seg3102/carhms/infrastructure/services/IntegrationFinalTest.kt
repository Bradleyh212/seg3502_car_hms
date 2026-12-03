package ca.uottawa.seg3102.carhms.infrastructure.services

import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.EmergencyContact
import ca.uottawa.seg3102.carhms.application.dtos.queries.HikerDetails
import ca.uottawa.seg3102.carhms.application.dtos.results.OrganizerCertificationDetails
import ca.uottawa.seg3102.carhms.application.usecases.GeoPoint
import ca.uottawa.seg3102.carhms.application.usecases.HikeRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikeRegistrationRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikeState
import ca.uottawa.seg3102.carhms.application.usecases.HikerRecord
import ca.uottawa.seg3102.carhms.application.usecases.HmsRepository
import ca.uottawa.seg3102.carhms.application.usecases.TrailGeography
import ca.uottawa.seg3102.carhms.application.usecases.TrailMaps
import ca.uottawa.seg3102.carhms.infrastructure.config.DEMO_ORGANIZER
import ca.uottawa.seg3102.carhms.infrastructure.config.DemoHikes
import ca.uottawa.seg3102.carhms.infrastructure.config.DemoTrailCatalog
import ca.uottawa.seg3102.carhms.infrastructure.persistence.NccTrailReplica
import ca.uottawa.seg3102.carhms.infrastructure.scheduling.HikeScheduler
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.containers.PostgreSQLContainer
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Import(IntegrationFinalTest.FixedClock::class)
internal class IntegrationFinalTest @Autowired constructor(
    private val repo: HmsRepository,
    private val jdbc: JdbcTemplate,
    private val replica: NccTrailReplica,
    private val map: TrailMaps,
    private val scheduler: HikeScheduler,
    private val weather: OpenMeteoWeather,
    private val queue: NotificationOutbox,
    private val json: ObjectMapper,
) {
    @TestConfiguration
    class FixedClock {
        @Bean @Primary
        fun testClock(): Clock = clock
    }

    @BeforeEach
    fun resetTestLedger() {
        jdbc.update("delete from trail_replication")
        jdbc.update("delete from notification_outbox")
    }

    @Test
    fun snapshotRefreshPreservesOldReferencesAndMeetingPoint() {
        val trail = trail(11)
        replica.replace(listOf(trail), clock.instant())
        val point = GeoPoint(45.412, -75.781)
        val hike = seedHike("NCC-11", 4).copy(meetingPoint = point)
        repo.saveHike(hike)
        assertEquals(point, repo.findHike(hike.id)?.meetingPoint)
        assertEquals(trail.geography, map.forHike(hike.id).geography)
        assertFailsWith<IllegalArgumentException> { replica.replace(emptyList(), clock.instant().plusSeconds(1)) }
        assertEquals(trail.geography, replica.geometry("NCC-11"))
        replica.replace(listOf(trail(12)), clock.instant().plusSeconds(2))
        assertEquals("NCC-11", repo.findHike(hike.id)?.trailId)
        assertEquals(false, repo.findTrail("NCC-11")?.allowsHiking)
        assertEquals(point, map.forHike(hike.id).meetingPoint)
        assertEquals(trail.geography, replica.geometry("NCC-11"))
    }

    @Test
    fun failedProviderRefreshPreservesGeometryAndSuccessTimestamp() {
        val trail = trail(42)
        val initial = replica.replace(listOf(trail), clock.instant())
        val failing = NccTrails(replica, clock, json, "http://127.0.0.1:0", false,
            Duration.ofSeconds(1), Duration.ofSeconds(1))
        val after = failing.refresh()

        assertEquals(false, after.updated)
        assertEquals(initial.count, after.count)
        assertEquals(initial.lastSuccessAt, after.lastSuccessAt)
        assertNotNull(after.lastSuccessAt)
        assertEquals(trail.geography, replica.geometry("NCC-42"))
        assertEquals(true, repo.findTrail("NCC-42")?.allowsHiking)
    }

    @Test
    fun demoStartsWithoutProviderAndSeedsSixEligibleHikesFromLastSnapshotOnlyOnce() {
        val organizer = HikerRecord(DEMO_ORGANIZER, HikerDetails("Démo", "555", "Ottawa", LocalDate.parse("1990-01-01"),
            EmergencyContact("Contact", "555"), SkillLevel.ADVANCED), organizerCertification =
            OrganizerCertificationDetails("TEST", now.toLocalDate(), now.toLocalDate().plusMonths(1), TrailDifficulty.DIFFICULT))
        repo.saveHiker(organizer)
        val lastSnapshot = (101L..108L).map(::trail).mapIndexed { index, trail ->
            when (index) {
                6 -> trail.copy(difficulty = TrailDifficulty.VERY_DIFFICULT)
                7 -> trail.copy(season = "Summer / Été")
                else -> trail.copy(difficulty = TrailDifficulty.entries[index % 3])
            }
        }
        val demo = DemoHikes(repo, jdbc, replica, DemoTrailCatalog(repo, replica), clock)
        val provider = NccTrails(replica, clock, json, "http://127.0.0.1:0", false,
            Duration.ofSeconds(1), Duration.ofSeconds(1))
        val currentIds = repo.hikes().map { it.id }.toSet()
        assertNull(provider.refresh().lastSuccessAt)
        demo.initialize()
        assertEquals(currentIds, repo.hikes().map { it.id }.toSet())

        val snapshot = replica.replace(lastSnapshot, clock.instant())
        val userHike = seedHike("NCC-101", 5).copy(title = "Randonnée créée par un utilisateur")
        repo.saveHike(userHike)
        assertEquals(snapshot.lastSuccessAt, provider.refresh().lastSuccessAt)
        demo.initialize()
        val added = repo.hikes().filter { it.id !in currentIds && it.id != userHike.id }
        assertEquals(6, added.size)
        assertEquals(6, added.map { it.trailId }.distinct().size)
        assertEquals(6, added.map { it.startsAt.toLocalDate() }.distinct().size)
        assertTrue(added.map { it.capacity }.distinct().size > 1)
        assertEquals(TrailDifficulty.entries.take(3).toSet(), added.map { repo.findTrail(it.trailId)?.difficulty }.toSet())
        added.forEach { hike ->
            val persistedTrail = assertNotNull(repo.findTrail(hike.trailId))
            assertTrue(persistedTrail.openOn(hike.startsAt.toLocalDate()))
            assertEquals(replica.geometry(hike.trailId)?.lines?.first()?.first(), assertNotNull(hike.meetingPoint))
        }

        val retained = added.first().copy(title = "Randonnée de démonstration modifiée")
        repo.saveHike(retained)
        DemoHikes(repo, jdbc, replica, DemoTrailCatalog(repo, replica), Clock.offset(clock, Duration.ofDays(3))).initialize()
        assertEquals(added.map { if (it.id == retained.id) retained else it }.toSet(),
            repo.hikes().filter { it.id !in currentIds && it.id != userHike.id }.toSet())
        assertEquals(userHike, repo.findHike(userHike.id))
    }

    @Test
    fun demoRetiresOnlyKnownUnusedFictionalHikesAndPreservesDependentRecords() {
        if (repo.findHiker(DEMO_ORGANIZER) == null) {
            repo.saveHiker(HikerRecord(DEMO_ORGANIZER, HikerDetails("Démo", "555", "Ottawa", LocalDate.parse("1990-01-01"),
                EmergencyContact("Contact", "555"), SkillLevel.ADVANCED)))
        }
        fun oldHike(suffix: String, trailName: String, difficulty: String, start: String, title: String): HikeRecord {
            val trailId = "DEMO-$suffix"
            jdbc.update(
                """insert into trails (id, name, difficulty, start_location, in_capital_region, allows_hiking,
                          season_opens, season_closes, source)
                   values (?, ?, ?, ?, true, true, ?, ?, 'démonstration')""",
                trailId, trailName, difficulty, start, now.toLocalDate().minusYears(1), now.toLocalDate().plusYears(5),
            )
            return HikeRecord(UUID.nameUUIDFromBytes("carhms-demo-$trailId".toByteArray(Charsets.UTF_8)), title,
                "Sortie guidée de démonstration.", trailId, DEMO_ORGANIZER, now.plusDays(5), Duration.ofHours(2),
                now.plusDays(4), 1, changedBy = DEMO_ORGANIZER).also(repo::saveHike)
        }
        val untouched = oldHike("FORET", "Boucle de la forêt", "EASY", "Stationnement fictif A", "Randonnée en forêt")
        val booked = oldHike("RIVIERE", "Le long de la rivière", "MODERATE", "Stationnement fictif B", "Sortie au bord de la rivière")
        val userHike = booked.copy(id = UUID.randomUUID(), title = "Sortie personnelle")
        repo.saveHike(userHike)
        repo.saveRegistration(HikeRegistrationRecord(booked.id, DEMO_ORGANIZER, now, RegistrationStatus.CONFIRMED))

        val demo = DemoHikes(repo, jdbc, replica, DemoTrailCatalog(repo, replica), clock)
        repeat(2) { demo.initialize() }
        assertNull(repo.findHike(untouched.id))
        assertNull(repo.findTrail(untouched.trailId))
        assertEquals(booked, repo.findHike(booked.id))
        assertEquals(userHike, repo.findHike(userHike.id))
        assertEquals(RegistrationStatus.CONFIRMED, repo.findRegistration(booked.id, DEMO_ORGANIZER)?.status)
        assertEquals(false, repo.findTrail(booked.trailId)?.allowsHiking)
    }

    @Test
    fun schedulerClosesOnceAndQueuesOneReminderEvenWithWeatherUnavailable() {
        replica.replace(listOf(trail(14)), clock.instant().plusSeconds(10))
        val closing = seedHike("NCC-14", 2).copy(registrationDeadline = now.minusMinutes(5))
        val reminder = seedHike("NCC-14", 1).copy(registrationDeadline = now.plusHours(1))
        repo.saveHike(closing)
        repo.saveHike(reminder)
        repo.saveRegistration(HikeRegistrationRecord(reminder.id, reminder.organizerEmail, now, RegistrationStatus.CONFIRMED))
        scheduler.closeDue()
        scheduler.closeDue()
        assertEquals(HikeState.CLOSED, repo.findHike(closing.id)?.state)
        assertEquals("system@cairn.invalid", repo.findHike(closing.id)?.changedBy)
        assertEquals(1, jdbc.queryForObject(
            "select count(*) from hike_transitions where hike_id = ? and new_state = 'CLOSED'", Int::class.javaObjectType, closing.id,
        ))

        repeat(2) { weather.withoutProvider { scheduler.remindDue() } }
        val notifications = jdbc.queryForList("select body from notification_outbox where dedup_key like ?",
            String::class.java, "reminder:${reminder.id}:%")
        assertEquals(1, notifications.size)
        assertTrue("Avertissement météo" !in notifications.single())
        jdbc.update("delete from notification_outbox where dedup_key like ?", "reminder:${reminder.id}:%")
    }

    @Test
    fun outboxRollsBackWithBusinessTransactionAndRetriesAfterSmtpFailure() {
        val key = "test:" + UUID.randomUUID()
        assertFailsWith<IllegalStateException> {
            repo.transaction {
                queue.enqueue(key, "fixture@example.test", "Test", "Annulé")
                error("simulated rollback")
            }
        }
        assertEquals(0, jdbc.queryForObject("select count(*) from notification_outbox where dedup_key = ?", Int::class.javaObjectType, key))
        repo.transaction { repeat(2) { queue.enqueue(key, "fixture@example.test", "Test", "Intention validée") } }
        NotificationDelivery(queue, clock) { throw IllegalStateException("smtp unavailable") }.deliverBatch()
        assertEquals("RETRY", jdbc.queryForObject("select status from notification_outbox where dedup_key = ?", String::class.java, key))
        assertNull(queue.claim(clock.instant().plusSeconds(29)))
        val retry = assertNotNull(queue.claim(clock.instant().plusSeconds(30)))
        assertEquals(2, retry.attempt)
        queue.sent(retry, clock.instant().plusSeconds(31))
        assertEquals("SENT", jdbc.queryForObject("select status from notification_outbox where dedup_key = ?", String::class.java, key))
    }

    private fun seedHike(trail: String, days: Long): HikeRecord {
        val email = "${UUID.randomUUID()}@example.test"
        repo.saveHiker(HikerRecord(email, HikerDetails("Fixture", "555", "Ottawa", LocalDate.parse("1990-01-01"),
            EmergencyContact("Contact", "555"), SkillLevel.ADVANCED)))
        return HikeRecord(UUID.randomUUID(), "Démo", "Test", trail, email, now.plusDays(days),
            Duration.ofHours(2), now.plusHours(1), 5)
    }

    private fun trail(id: Long) = NccTrail(id, "Sentier test $id", TrailDifficulty.EASY, null,
        "Year-Round / Toute l'année", null, null, null,
        TrailGeography(listOf(listOf(GeoPoint(45.412, -75.781), GeoPoint(45.414, -75.779)))))

    companion object {
        private val clock = Clock.fixed(Instant.parse("2030-06-12T14:00:00Z"), ZoneId.of("America/Toronto"))
        private val now = clock.instant().atZone(clock.zone).toOffsetDateTime()
        private val postgres = PostgreSQLContainer<Nothing>("postgres:16-alpine")

        @JvmStatic
        @DynamicPropertySource
        fun database(registry: DynamicPropertyRegistry) {
            postgres.start()
            registry.add("spring.datasource.url", postgres::getJdbcUrl)
            registry.add("spring.datasource.username", postgres::getUsername)
            registry.add("spring.datasource.password", postgres::getPassword)
        }
    }
}
