package ca.uottawa.seg3102.carhms.infrastructure

import ca.uottawa.seg3102.carhms.CarHmsApplication
import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.SignUpStatus
import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.CancelHikeRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.CancelSignUpRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.EmergencyContact
import ca.uottawa.seg3102.carhms.application.dtos.queries.HikerDetails
import ca.uottawa.seg3102.carhms.application.dtos.queries.RegisterHikerRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.SignUpForHikeRequest
import ca.uottawa.seg3102.carhms.application.dtos.results.OrganizerCertificationDetails
import ca.uottawa.seg3102.carhms.application.usecases.*
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.boot.WebApplicationType
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.dao.DataIntegrityViolationException
import jakarta.persistence.EntityManagerFactory
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.orm.jpa.EntityManagerFactoryUtils
import org.springframework.security.crypto.password.PasswordEncoder
import org.testcontainers.containers.PostgreSQLContainer
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.sql.DataSource
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PostgresInfrastructureTest {
    private val database = PostgreSQLContainer<Nothing>("postgres:16-alpine")
    private var context: ConfigurableApplicationContext? = null
    private val app get() = checkNotNull(context)
    private val repository get() = app.getBean(HmsRepository::class.java)
    private val jdbc get() = JdbcTemplate(app.getBean(DataSource::class.java))

    @BeforeAll
    fun start() {
        database.start()
        context = startApplication()
    }

    @AfterAll
    fun stop() {
        try {
            context?.close()
        } finally {
            database.stop()
        }
    }

    @Test
    fun `Spring starts with all use cases and reloads stored aggregates after restart`() {
        val commands = listOf(
            BrowseHikes::class.java, RegisterHiker::class.java, UpdateHiker::class.java, CreateHike::class.java,
            SignUpForHike::class.java, CancelSignUp::class.java, CancelHike::class.java, CloseHike::class.java,
            SendHikeReminder::class.java,
        )
        commands.forEach { assertNotNull(app.getBean(it)) }
        val hike = seedHike()
        val certificate = OrganizerCertificationDetails("CERT-1", NOW.toLocalDate(), NOW.toLocalDate().plusYears(1), TrailDifficulty.DIFFICULT)
        val organizer = requireNotNull(repository.findHiker(hike.organizerEmail))
            .copy(legalGuardianName = "Camille Martin", organizerCertification = certificate)
        repository.saveHiker(organizer)
        val invitation = "restart-${UUID.randomUUID()}"
        val email = newEmail()
        repository.saveInvitation(InvitationRecord(invitation))
        app.getBean(RegisterHiker::class.java).registerHiker(registration(email, invitation))
        val hash = assertNotNull(repository.findCredential(email))
        assertTrue(hash.startsWith("{bcrypt}"))
        assertTrue(app.getBean(PasswordEncoder::class.java).matches(TEST_PASSWORD, hash))
        val signup = HikeRegistrationRecord(hike.id, email, NOW, RegistrationStatus.CONFIRMED)
        repository.transaction {
            repository.findHike(hike.id)
            repository.saveRegistration(signup)
            repository.saveHike(hike.copy(state = HikeState.FULL, changedBy = email))
        }

        app.close()
        context = startApplication()

        assertEquals(hike.copy(state = HikeState.FULL, changedBy = email), repository.findHike(hike.id))
        assertEquals(organizer, repository.findHiker(hike.organizerEmail.uppercase()))
        assertEquals(hike.trailId, repository.findTrailByName("sentier ${hike.trailId}")?.id)
        assertEquals(listOf(signup), repository.registrationsForHiker(email.uppercase()))
        assertEquals(hash, repository.findCredential(email))
        assertEquals(InvitationRecord(invitation, email), repository.findInvitation(invitation))
        assertEquals(listOf("OPEN", "FULL"), transitions(hike.id))
    }

    @Test
    fun `rollback reverses flushed changes to profile credential invitation and hike history`() {
        val email = newEmail()
        val code = "rollback-${UUID.randomUUID()}"
        val hike = seedHike()
        repository.saveInvitation(InvitationRecord(code))
        assertFailsWith<IllegalStateException> {
            repository.transaction {
                app.getBean(RegisterHiker::class.java).registerHiker(registration(email, code))
                val current = requireNotNull(repository.findHike(hike.id))
                repository.saveHike(current.copy(state = HikeState.CANCELLED, cancellationReason = "Pluie"))
                val factory = app.getBean(EntityManagerFactory::class.java)
                checkNotNull(EntityManagerFactoryUtils.getTransactionalEntityManager(factory)).flush()
                assertNotNull(repository.findCredential(email))
                assertEquals(email, repository.findInvitation(code)?.consumedBy)
                assertEquals(listOf("OPEN", "CANCELLED"), transitions(hike.id))
                error("Échec simulé après écriture")
            }
        }
        assertNull(repository.findHiker(email))
        assertNull(repository.findCredential(email))
        assertEquals(InvitationRecord(code), repository.findInvitation(code))
        assertEquals(hike, repository.findHike(hike.id))
        assertEquals(listOf("OPEN"), transitions(hike.id))
    }

    @Test
    fun `the credentials table rejects plaintext`() {
        val email = newEmail()
        repository.saveHiker(HikerRecord(email, DETAILS))
        assertFailsWith<DataIntegrityViolationException> { repository.saveCredential(email, TEST_PASSWORD) }
        assertNull(repository.findCredential(email))
    }

    @Test
    fun `only one request consumes an invitation and only one profile owns an email`() {
        val register = app.getBean(RegisterHiker::class.java)
        val code = "shared-${UUID.randomUUID()}"
        repository.saveInvitation(InvitationRecord(code))
        val emails = listOf(newEmail(), newEmail())
        val invitationResults = concurrently(emails) { register.registerHiker(registration(it, code)) }
        val winner = emails.zip(invitationResults).single { it.second.isSuccess }.first
        val loser = emails.single { it != winner }
        assertTrue(invitationResults.single { it.isFailure }.exceptionOrNull() is CommandRejectedException)
        assertEquals(winner, repository.findInvitation(code)?.consumedBy)
        assertNotNull(repository.findCredential(winner))
        assertNull(repository.findHiker(loser))
        assertNull(repository.findCredential(loser))

        val codes = listOf("first-${UUID.randomUUID()}", "second-${UUID.randomUUID()}")
        codes.forEach { repository.saveInvitation(InvitationRecord(it)) }
        val address = newEmail()
        val duplicateResults = concurrently(codes) { register.registerHiker(registration(address, it)) }
        assertEquals(1, duplicateResults.count { it.isSuccess })
        assertTrue(duplicateResults.single { it.isFailure }.exceptionOrNull() is CommandRejectedException)
        assertEquals(listOf(address), codes.mapNotNull { repository.findInvitation(it)?.consumedBy })
    }

    @Test
    fun `concurrent signups respect capacity and cancellations promote in stable queue order`() {
        val hike = seedHike()
        val hikers = List(3) { newEmail() }
        hikers.forEach { repository.saveHiker(HikerRecord(it, DETAILS)) }
        val results = concurrently(hikers) { email ->
            SignUpForHikeHandler(repository, principal(email), NO_EMAIL, NO_EVENTS, CLOCK)
                .signUpForHike(SignUpForHikeRequest(email, hike.id))
        }.map { it.getOrThrow() }
        assertEquals(1, results.count { it.status == SignUpStatus.CONFIRMED })
        assertEquals(listOf(1, 2), results.mapNotNull { it.waitlistPosition }.sorted())
        assertEquals(HikeState.FULL, repository.findHike(hike.id)?.state)
        val initial = repository.registrationsForHike(hike.id)
        val confirmed = initial.single { it.status == RegistrationStatus.CONFIRMED }
        val waiting = initial.filter { it.status == RegistrationStatus.WAITLISTED }
        assertEquals(2, waiting.size)

        val cancellations = concurrently(listOf(confirmed.hikerEmail, confirmed.hikerEmail)) { email ->
            CancelSignUpHandler(repository, principal(email), NO_EMAIL, NO_EVENTS, CLOCK)
                .cancelSignUp(CancelSignUpRequest(email, hike.id))
        }
        assertEquals(1, cancellations.count { it.isSuccess })
        assertTrue(cancellations.single { it.isFailure }.exceptionOrNull() is CommandRejectedException)
        assertEquals(RegistrationStatus.CANCELLED, repository.findRegistration(hike.id, confirmed.hikerEmail)?.status)
        assertEquals(RegistrationStatus.CONFIRMED, repository.findRegistration(hike.id, waiting.first().hikerEmail)?.status)
        assertEquals(RegistrationStatus.WAITLISTED, repository.findRegistration(hike.id, waiting.last().hikerEmail)?.status)
        assertEquals(listOf("OPEN", "FULL"), transitions(hike.id))

        val rejoined = SignUpForHikeHandler(repository, principal(confirmed.hikerEmail), NO_EMAIL, NO_EVENTS, CLOCK)
            .signUpForHike(SignUpForHikeRequest(confirmed.hikerEmail, hike.id))
        assertEquals(2, rejoined.waitlistPosition)
        val waitingAfterRejoin = repository.registrationsForHike(hike.id)
            .filter { it.status == RegistrationStatus.WAITLISTED }
        assertEquals(listOf(waiting.last().hikerEmail, confirmed.hikerEmail), waitingAfterRejoin.map { it.hikerEmail })

        val organizer = principal(hike.organizerEmail, HmsRole.ORGANIZER)
        CancelHikeHandler(repository, organizer, NO_EMAIL, NO_EVENTS, CLOCK)
            .cancelHike(CancelHikeRequest(hike.organizerEmail, hike.id, "Pluie"))
        assertTrue(repository.registrationsForHike(hike.id).all { it.status == RegistrationStatus.CANCELLED })
        assertEquals(listOf("OPEN", "FULL", "CANCELLED"), transitions(hike.id))
        assertEquals(
            mapOf("previous_state" to "FULL", "actor_email" to hike.organizerEmail, "reason" to "Pluie"),
            jdbc.queryForMap(
                "select previous_state, actor_email, reason from hike_transitions where hike_id = ? and new_state = 'CANCELLED'",
                hike.id,
            ),
        )
    }

    @Test
    fun `a signup waiting for the hike lock sees the committed cancellation`() {
        val hike = seedHike()
        val email = newEmail()
        repository.saveHiker(HikerRecord(email, DETAILS))
        val executor = Executors.newSingleThreadExecutor()
        try {
            val started = CountDownLatch(1)
            val signup = repository.transaction {
                val locked = requireNotNull(repository.findHike(hike.id))
                val pending = executor.submit(Callable {
                    started.countDown()
                    runCatching {
                        SignUpForHikeHandler(repository, principal(email), NO_EMAIL, NO_EVENTS, CLOCK)
                            .signUpForHike(SignUpForHikeRequest(email, hike.id))
                    }
                })
                assertTrue(started.await(10, TimeUnit.SECONDS))
                awaitHikeLockWaiter()
                repository.saveHike(locked.copy(state = HikeState.CANCELLED, cancellationReason = "Pluie", changedBy = hike.organizerEmail))
                pending
            }
            assertTrue(signup.get(15, TimeUnit.SECONDS).exceptionOrNull() is CommandRejectedException)
            assertTrue(repository.registrationsForHike(hike.id).isEmpty())
            assertEquals(listOf("OPEN", "CANCELLED"), transitions(hike.id))
        } finally {
            executor.shutdownNow()
        }
    }

    private fun awaitHikeLockWaiter() {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < deadline) {
            jdbc.execute("select pg_stat_clear_snapshot()")
            val waiting = jdbc.queryForObject(
                """select exists (select 1 from pg_stat_activity
                   where pid <> pg_backend_pid() and datname = current_database()
                     and wait_event_type = 'Lock' and query ilike '% from hikes %')""",
                Boolean::class.javaObjectType,
            )
            if (waiting == true) return
            Thread.sleep(20)
        }
        error("Aucune inscription n’a attendu le verrou de la randonnée")
    }

    private fun startApplication() = SpringApplicationBuilder(CarHmsApplication::class.java)
        .web(WebApplicationType.NONE)
        .run(
            "--spring.datasource.url=${database.jdbcUrl}",
            "--spring.datasource.username=${database.username}",
            "--spring.datasource.password=${database.password}",
        )

    private fun seedHike(): HikeRecord {
        val trailId = UUID.randomUUID().toString()
        val organizer = newEmail()
        repository.saveHiker(HikerRecord(organizer, DETAILS))
        jdbc.update(
            """insert into trails (id, name, difficulty, start_location, in_capital_region,
               allows_hiking, season_opens, season_closes, source) values (?, ?, 'EASY', 'Ottawa', true, true, ?, ?, 'fixture')""",
            trailId, "Sentier $trailId", NOW.toLocalDate().minusDays(10), NOW.toLocalDate().plusDays(30),
        )
        return HikeRecord(
            UUID.randomUUID(), "Randonnée", "Sortie guidée", trailId, organizer, NOW.plusDays(3),
            Duration.ofMinutes(95).plusNanos(123), NOW.plusDays(1), 1,
        ).also(repository::saveHike)
    }

    private fun transitions(hikeId: UUID) = jdbc.queryForList(
        "select new_state from hike_transitions where hike_id = ? order by id", String::class.java, hikeId,
    )

    private fun registration(email: String, code: String) =
        RegisterHikerRequest(email, TEST_PASSWORD, code, DETAILS, true)

    private fun newEmail() = "${UUID.randomUUID()}@example.test"

    private fun principal(email: String, role: HmsRole = HmsRole.HIKER) = object : HmsAuthentication {
        override fun authenticatedEmail(): String = email
        override fun roles(email: String) = if (email == authenticatedEmail()) setOf(role) else emptySet()
        override fun preparePassword(email: String, password: String): String = error("Ce test n’enregistre aucun mot de passe")
    }

    private fun <T, R> concurrently(inputs: List<T>, action: (T) -> R): List<Result<R>> {
        val executor = Executors.newFixedThreadPool(inputs.size)
        val ready = CountDownLatch(inputs.size)
        val start = CountDownLatch(1)
        try {
            val tasks = inputs.map { input ->
                executor.submit(Callable {
                    ready.countDown()
                    check(start.await(10, TimeUnit.SECONDS))
                    runCatching { action(input) }
                })
            }
            assertTrue(ready.await(10, TimeUnit.SECONDS))
            start.countDown()
            return tasks.map { it.get(15, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }
    }

    private companion object {
        const val TEST_PASSWORD = "mot-de-passe-pour-test"
        val NOW = OffsetDateTime.parse("2027-06-08T12:00:00-04:00")
        val CLOCK: Clock = Clock.fixed(NOW.toInstant(), NOW.offset)
        val DETAILS = HikerDetails(
            "Léa Martin", "613-555-0140", "Ottawa", LocalDate.of(1990, 1, 1),
            EmergencyContact("Camille Martin", "613-555-0141"), SkillLevel.BEGINNER,
        )
        val NO_EMAIL = object : HmsEmailGateway {
            override fun send(recipient: String, subject: String, body: String) = Unit
        }
        val NO_EVENTS = object : HmsEventPublisher {
            override fun publish(event: HmsEvent) = Unit
        }
    }
}
