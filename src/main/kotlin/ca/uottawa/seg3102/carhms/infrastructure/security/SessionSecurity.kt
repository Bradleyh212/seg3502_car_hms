package ca.uottawa.seg3102.carhms.infrastructure.security

import ca.uottawa.seg3102.carhms.application.usecases.AccountSessions
import ca.uottawa.seg3102.carhms.application.usecases.HmsAuthentication
import ca.uottawa.seg3102.carhms.infrastructure.web.ApiError
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.ProviderManager
import org.springframework.security.authentication.dao.DaoAuthenticationProvider
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.csrf.CookieCsrfTokenRepository
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler
import org.springframework.security.web.csrf.CsrfTokenRequestHandler
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler
import java.util.function.Supplier

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
internal class SessionSecurity {
    @Bean
    fun sessionContext() = HttpSessionSecurityContextRepository()

    @Bean
    fun csrfTokens(@Value("\${server.servlet.session.cookie.secure}") secure: Boolean): CookieCsrfTokenRepository =
        CookieCsrfTokenRepository.withHttpOnlyFalse().apply {
            setCookieCustomizer { cookie -> cookie.path("/").sameSite("Lax").secure(secure) }
        }

    @Bean
    fun sessionRotation(csrf: CookieCsrfTokenRepository) = CompositeSessionAuthenticationStrategy(
        listOf(ChangeSessionIdAuthenticationStrategy(), CsrfAuthenticationStrategy(csrf)),
    )

    @Bean
    @Suppress("DEPRECATION")
    fun loginAuthentication(users: UserDetailsService, passwords: PasswordEncoder): AuthenticationManager {
        val provider = DaoAuthenticationProvider()
        provider.setUserDetailsService(users)
        provider.setPasswordEncoder(passwords)
        return ProviderManager(provider)
    }

    @Bean
    fun accountSessions(
        manager: AuthenticationManager,
        rotation: CompositeSessionAuthenticationStrategy,
        context: HttpSessionSecurityContextRepository,
        csrf: CookieCsrfTokenRepository,
        request: HttpServletRequest,
        response: HttpServletResponse,
        identity: HmsAuthentication,
    ) = AccountSessions(SpringSessionGateway(manager, rotation, context, csrf, request, response), identity)

    @Bean
    fun apiSecurity(
        http: HttpSecurity,
        context: HttpSessionSecurityContextRepository,
        csrf: CookieCsrfTokenRepository,
        json: ObjectMapper,
    ): SecurityFilterChain {
        http
            .csrf { it.csrfTokenRepository(csrf).csrfTokenRequestHandler(AngularCsrfHandler()) }
            .securityContext { it.securityContextRepository(context).requireExplicitSave(true) }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED) }
            .authorizeHttpRequests { rules ->
                rules
                    .requestMatchers(HttpMethod.GET, "/healthz", "/api/hikes", "/api/hikes/{id}/map", "/api/auth/csrf").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/hikers").permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                    .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
                    .requestMatchers("/api/admin/**").hasRole("ADMINISTRATOR")
                    .requestMatchers(HttpMethod.GET, "/api/manage/trails").hasRole("ORGANIZER")
                    .requestMatchers(HttpMethod.GET, "/api/manage/hikes", "/api/manage/organizers", "/api/manage/trails/{id}/geometry")
                    .hasAnyRole("ORGANIZER", "ADMINISTRATOR")
                    .requestMatchers(HttpMethod.POST, "/api/hikes").hasRole("ORGANIZER")
                    .requestMatchers(HttpMethod.POST, "/api/hikes/{id}/cancellation").hasAnyRole("ORGANIZER", "ADMINISTRATOR")
                    .requestMatchers(HttpMethod.POST, "/api/hikes/{id}/registration").hasRole("HIKER")
                    .requestMatchers(HttpMethod.DELETE, "/api/hikes/{id}/registration").hasRole("HIKER")
                    .requestMatchers(HttpMethod.GET, "/api/hikes/available", "/api/me/registrations", "/api/me/profile")
                    .hasRole("HIKER")
                    .requestMatchers(HttpMethod.GET, "/api/hikes/{id}").hasAnyRole("HIKER", "ADMINISTRATOR")
                    .requestMatchers(HttpMethod.PUT, "/api/me/profile").hasRole("HIKER")
                    .anyRequest().denyAll()
            }
            .requestCache { it.disable() }
            .logout { it.disable() }
            .exceptionHandling {
                it.authenticationEntryPoint { _, response, _ ->
                    writeError(response, json, 401, ApiError("UNAUTHENTICATED", "Une connexion est requise"))
                }
                it.accessDeniedHandler { _, response, _ ->
                    writeError(response, json, 403, ApiError("FORBIDDEN", "Accès refusé ou jeton CSRF invalide"))
                }
            }
        return http.build()
    }

    private fun writeError(response: HttpServletResponse, json: ObjectMapper, status: Int, error: ApiError) {
        response.status = status
        response.contentType = "application/json"
        response.characterEncoding = "UTF-8"
        json.writeValue(response.outputStream, error)
    }
}

/** Angular echoes the raw cookie value in the header. Rendered token attributes use XOR protection. */
private class AngularCsrfHandler : CsrfTokenRequestHandler {
    private val plain = CsrfTokenRequestAttributeHandler()
    private val xor = XorCsrfTokenRequestAttributeHandler()

    override fun handle(request: HttpServletRequest, response: HttpServletResponse, deferred: Supplier<CsrfToken>) {
        xor.handle(request, response, deferred)
    }

    override fun resolveCsrfTokenValue(request: HttpServletRequest, token: CsrfToken): String? =
        if (!request.getHeader(token.headerName).isNullOrBlank()) plain.resolveCsrfTokenValue(request, token)
        else xor.resolveCsrfTokenValue(request, token)
}
