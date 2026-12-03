package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.application.usecases.HikeRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikerDirectory
import ca.uottawa.seg3102.carhms.application.usecases.HmsRepository
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.testcontainers.containers.PostgreSQLContainer
import java.time.Clock
import java.time.Duration
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@SpringBootTest(properties = ["spring.profiles.active=demo", "CAR_HMS_DEMO_PASSWORD=Cairn-local-test-2026", "CAR_HMS_SECURE_COOKIES=false"])
@AutoConfigureMockMvc
class ApiPostgresTest @Autowired constructor(
    private val mvc: MockMvc,
    private val json: ObjectMapper,
    private val repository: HmsRepository,
    private val directory: HikerDirectory,
    private val jdbc: JdbcTemplate,
    private val encoder: PasswordEncoder,
    private val clock: Clock,
) {
    @BeforeEach
    fun installTestTrail() {
        val date = ZonedDateTime.now(clock).toLocalDate()
        jdbc.update(
            """insert into trails (id, name, difficulty, start_location, in_capital_region, allows_hiking,
                      season_opens, season_closes, source)
               values ('DEMO-FORET', 'Boucle de la forêt', 'EASY', 'Stationnement fictif A', true, true, ?, ?, 'test')
               on conflict (id) do nothing""",
            date.minusYears(1), date.plusYears(1),
        )
    }

    @Test
    fun `public output is private and sessions rotate and expire on logout`() {
        val starts = ZonedDateTime.now(clock).plusDays(3).withHour(10).toOffsetDateTime()
        repository.saveHike(HikeRecord(UUID.randomUUID(), "Randonnée en forêt", "Fixture de recette", "DEMO-FORET",
            ORGANIZER, starts, Duration.ofHours(2), starts.minusDays(1), 1))
        val open = perform(get("/api/hikes").param("trail", "forêt"), 200).body()
        assertEquals(1, open.size())
        assertEquals("Jo Lévesque", open[0]["organizerName"].asText())
        assertTrue("email" !in open.toString().lowercase())
        perform(get("/api/me/profile"), 401)
        perform(post("/api/auth/login").json(credentials(HIKER)), 403)
        perform(post("/api/auth/login").csrf(csrfToken()).json(credentials(HIKER, "incorrect")), 401)
        val previous = MockHttpSession()
        val oldId = previous.id
        val hiker = login(HIKER, previous)
        assertNotEquals(oldId, hiker.id)
        val profile = perform(get("/api/me/profile").session(hiker), 200).body()
        assertEquals(HIKER, profile["email"].asText())
        perform(get("/api/admin/hikers").session(hiker), 403)
        perform(post("/api/hikes").session(hiker).csrf(csrfToken(hiker)).json(hikeBody()), 403)
        perform(post("/api/auth/logout").session(hiker), 403)
        perform(post("/api/auth/logout").session(hiker).csrf(csrfToken(hiker)), 204)
        assertTrue(hiker.isInvalid)
        perform(get("/api/auth/me"), 401)
    }

    @Test
    fun `invitation profile role management hike signup and report use PostgreSQL`() {
        val guest = "invitation-test@cairn.example"
        val body = mapOf(
            "email" to guest, "password" to PASSWORD, "invitationCode" to "CAIRN-DEMO-001",
            "details" to profile("Nouveau randonneur"), "liabilityWaiverAccepted" to true,
        )
        perform(post("/api/hikers").json(body), 403)
        perform(post("/api/hikers").csrf(csrfToken()).json(body), 201)
        perform(post("/api/hikers").csrf(csrfToken()).json(body + ("email" to "duplicate@cairn.example")), 400)
        assertEquals(guest, repository.findInvitation("CAIRN-DEMO-001")?.consumedBy)
        val hash = assertNotNull(repository.findCredential(guest))
        assertTrue(hash.startsWith("{bcrypt}") && encoder.matches(PASSWORD, hash))
        assertTrue(directory.isAdministrator(ADMIN))
        val guestSession = login(guest)
        perform(put("/api/me/profile").session(guestSession).csrf(csrfToken(guestSession))
            .json(profile("Nom modifié")), 204)
        assertEquals("Nom modifié", repository.findHiker(guest)?.details?.name)

        val organizer = login(ORGANIZER)
        perform(post("/api/hikes").session(organizer).csrf(csrfToken(organizer))
            .json(hikeBody() + ("organizerEmail" to ADMIN)), 400)
        val id = perform(post("/api/hikes").session(organizer).csrf(csrfToken(organizer))
            .json(hikeBody()), 201).body()["hikeId"].asText()
        perform(post("/api/hikes/$id/cancellation").session(guestSession).csrf(csrfToken(guestSession))
            .json(mapOf("reason" to "Tentative interdite")), 403)
        val first = perform(post("/api/hikes/$id/registration").session(guestSession)
            .csrf(csrfToken(guestSession)), 201).body()
        assertEquals("CONFIRMED", first["status"].asText())
        val hiker = login(HIKER)
        val second = perform(post("/api/hikes/$id/registration").session(hiker).csrf(csrfToken(hiker)), 201).body()
        assertEquals("WAITLISTED", second["status"].asText())
        assertEquals(1, second["waitlistPosition"].asInt())
        perform(delete("/api/hikes/$id/registration").session(guestSession).csrf(csrfToken(guestSession)), 204)
        val promoted = perform(get("/api/me/registrations").session(hiker), 200).body()
        assertEquals("CONFIRMED", promoted.single { it["hikeId"].asText() == id }["status"].asText())

        val admin = login(ADMIN)
        val day = ZonedDateTime.now(clock).plusDays(5).toLocalDate()
        val report = perform(get("/api/admin/trail-usage").session(admin)
            .param("trailId", "DEMO-FORET").param("from", day.toString()).param("to", day.toString()), 200).body()
        assertEquals(1, report["hikes"].asInt())
        assertEquals(1, report["participants"].asInt())
        perform(put("/api/admin/hikers/$guest/membership").session(admin).csrf(csrfToken(admin))
            .json(mapOf("membershipStatus" to "SUSPENDED")), 204)
        perform(put("/api/admin/hikers/$guest/certification").session(admin).csrf(csrfToken(admin)).json(mapOf(
            "certificateNumber" to "TEST-ORG", "issuedOn" to day.minusDays(2).toString(),
            "expiresOn" to day.plusYears(1).toString(), "organizerLevel" to "EASY",
        )), 204)
        assertEquals("SUSPENDED", repository.findHiker(guest)?.membershipStatus?.name)
        assertEquals("TEST-ORG", repository.findHiker(guest)?.organizerCertification?.certificateNumber)
        val otherOrganizer = login(guest)
        perform(post("/api/hikes/$id/cancellation").session(otherOrganizer).csrf(csrfToken(otherOrganizer))
            .json(mapOf("reason" to "Randonnée d’un autre organisateur")), 403)
        perform(post("/api/hikes/$id/cancellation").session(admin).csrf(csrfToken(admin))
            .json(mapOf("reason" to "Sentier fermé")), 204)
        assertEquals("CANCELLED", jdbc.queryForObject("select state from hikes where id = cast(? as uuid)", String::class.java, id))
    }

    private fun perform(request: MockHttpServletRequestBuilder, status: Int): ResultActions {
        val result = mvc.perform(request)
        assertEquals(status, result.andReturn().response.status, result.andReturn().response.contentAsString)
        return result
    }

    private fun ResultActions.body() = json.readTree(andReturn().response.contentAsByteArray)

    private fun MockHttpServletRequestBuilder.json(body: Any) = contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsBytes(body))

    private fun MockHttpServletRequestBuilder.csrf(cookie: Cookie) = cookie(cookie).header("X-XSRF-TOKEN", cookie.value)

    private fun csrfToken(session: MockHttpSession? = null): Cookie {
        val request = get("/api/auth/csrf")
        session?.let(request::session)
        val token = assertNotNull(perform(request, 204).andReturn().response.getCookie("XSRF-TOKEN"))
        assertTrue(!token.isHttpOnly)
        return token
    }

    private fun login(email: String, existing: MockHttpSession? = null): MockHttpSession {
        val request = post("/api/auth/login").csrf(csrfToken(existing)).json(credentials(email))
        existing?.let(request::session)
        return perform(request, 200).andReturn().request.getSession(false) as MockHttpSession
    }

    private fun credentials(email: String, password: String = PASSWORD) = mapOf("email" to email, "password" to password)

    private fun profile(name: String) = mapOf(
        "name" to name, "phoneNumber" to "613-555-0199", "homeAddress" to "Ottawa",
        "dateOfBirth" to "1995-01-01", "emergencyContact" to mapOf("name" to "Camille", "phoneNumber" to "613-555-0170"),
        "skillLevel" to "EXPERT",
    )

    private fun hikeBody(): Map<String, Any> {
        val starts = ZonedDateTime.now(clock).plusDays(5).withHour(11).toOffsetDateTime()
        return mapOf(
            "title" to "Sortie de vérification", "description" to "Description de la sortie", "trailId" to "DEMO-FORET",
            "startsAt" to starts.toString(), "expectedDuration" to "PT2H",
            "registrationDeadline" to starts.minusDays(1).toString(), "capacity" to 1,
        )
    }

    companion object {
        private const val PASSWORD = "Cairn-local-test-2026"
        private const val ADMIN = "admin@cairn.example"
        private const val ORGANIZER = "organisateur@cairn.example"
        private const val HIKER = "randonneur@cairn.example"
        private val database = PostgreSQLContainer<Nothing>("postgres:16-alpine")

        @JvmStatic
        @DynamicPropertySource
        fun databaseProperties(properties: DynamicPropertyRegistry) {
            database.start()
            properties.add("spring.datasource.url", database::getJdbcUrl)
            properties.add("spring.datasource.username", database::getUsername)
            properties.add("spring.datasource.password", database::getPassword)
        }

        @JvmStatic
        @AfterAll
        fun stopDatabase() = database.stop()
    }
}
