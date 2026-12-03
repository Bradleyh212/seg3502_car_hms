package ca.uottawa.seg3102.carhms.infrastructure.web

import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.EmergencyContact
import ca.uottawa.seg3102.carhms.application.dtos.queries.HikerDetails
import ca.uottawa.seg3102.carhms.application.usecases.*
import ca.uottawa.seg3102.carhms.contracts.InMemoryRepositories
import ca.uottawa.seg3102.carhms.infrastructure.config.UseCaseConfiguration
import ca.uottawa.seg3102.carhms.infrastructure.security.HmsUserDetails
import ca.uottawa.seg3102.carhms.infrastructure.security.SecurityIdentity
import ca.uottawa.seg3102.carhms.infrastructure.security.SessionController
import ca.uottawa.seg3102.carhms.infrastructure.security.SessionSecurity
import ca.uottawa.seg3102.carhms.infrastructure.services.FoundationServices
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import jakarta.servlet.Filter
import jakarta.servlet.http.Cookie
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Bean
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import
import org.springframework.core.env.MapPropertySource
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.mock.web.MockServletContext
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext
import org.springframework.web.servlet.config.annotation.EnableWebMvc
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

@TestConfiguration(proxyBeanMethods = false)
@EnableWebMvc
@Import(
    SessionSecurity::class, SessionController::class, SecurityIdentity::class, HmsUserDetails::class,
    HikesController::class, HikersController::class, ApiErrors::class,
    UseCaseConfiguration::class, FoundationServices::class,
)
internal class ApiSecurityTestConfig {
    @Bean
    fun objectMapper(): ObjectMapper = jacksonObjectMapper()

    @Bean
    fun directory() = object : HikerDirectory {
        override fun hikers(): List<HikerRecord> = emptyList()
        override fun isAdministrator(email: String) = false
    }

    @Bean
    fun repository(encoder: PasswordEncoder): HmsRepository {
        val email = "hiker@example.test"
        val details = HikerDetails(
            "Lea", "613-555-0101", "Ottawa", LocalDate.of(1990, 1, 1),
            EmergencyContact("Camille", "613-555-0123"), SkillLevel.INTERMEDIATE,
        )
        val start = OffsetDateTime.now().plusDays(3)
        return InMemoryRepositories().apply {
            saveHiker(HikerRecord(email, details))
            saveCredential(email, encoder.encode("local-demo-check"))
            saveTrailRecord(TrailRecord("T1", "Forêt", TrailDifficulty.EASY, "Ottawa"))
            saveHike(HikeRecord(UUID.randomUUID(), "Sortie", "Description", "T1", email, start,
                Duration.ofHours(2), start.minusDays(1), 2))
        }
    }
}

class ApiSecurityTest {
    @Test
    fun `public browsing and session security with the existing repository double`() {
        AnnotationConfigWebApplicationContext().use { context ->
            context.servletContext = MockServletContext()
            context.environment.propertySources.addFirst(MapPropertySource("localSmoke", mapOf("server.servlet.session.cookie.secure" to "false")))
            context.register(ApiSecurityTestConfig::class.java)
            context.refresh()
            val mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters<org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder>(
                    context.getBean("springSecurityFilterChain", Filter::class.java),
                ).build()

            fun exchange(request: MockHttpServletRequestBuilder, status: Int): MvcResult {
                val result = mvc.perform(request).andReturn()
                check(result.response.status == status) { "Expected $status, got ${result.response.status}: ${result.response.contentAsString}" }
                return result
            }

            fun csrf(): Cookie = checkNotNull(exchange(get("/api/auth/csrf"), 204).response.getCookie("XSRF-TOKEN"))
            fun MockHttpServletRequestBuilder.withCsrf(token: Cookie) = cookie(token).header("X-XSRF-TOKEN", token.value)
            fun login(password: String): MockHttpServletRequestBuilder = post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""{"email":"hiker@example.test","password":"$password"}""")

            check("hiker@example.test" !in exchange(get("/api/hikes"), 200).response.contentAsString)
            exchange(get("/api/auth/me"), 401)
            exchange(login("local-demo-check"), 403)
            exchange(login("incorrect").withCsrf(csrf()), 401)
            val initial = MockHttpSession()
            val id = initial.id
            val result = exchange(login("local-demo-check").session(initial).withCsrf(csrf()), 200)
            val active = result.request.getSession(false) as MockHttpSession
            check(id != active.id)
            exchange(get("/api/auth/me").session(active), 200)
            exchange(get("/api/admin/hikers").session(active), 403)
            exchange(post("/api/hikes").session(active).withCsrf(csrf()), 403)
            exchange(post("/api/auth/logout").session(active), 403)
            exchange(post("/api/auth/logout").session(active).withCsrf(csrf()), 204)
            check(active.isInvalid)
            exchange(get("/api/auth/me"), 401)
        }
    }
}
