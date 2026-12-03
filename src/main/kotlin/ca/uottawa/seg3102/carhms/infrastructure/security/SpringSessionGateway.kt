package ca.uottawa.seg3102.carhms.infrastructure.security

import ca.uottawa.seg3102.carhms.application.usecases.InvalidCredentials
import ca.uottawa.seg3102.carhms.application.usecases.SessionGateway
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.csrf.CookieCsrfTokenRepository

internal class SpringSessionGateway(
    private val manager: AuthenticationManager,
    private val rotation: CompositeSessionAuthenticationStrategy,
    private val contextRepository: HttpSessionSecurityContextRepository,
    private val csrf: CookieCsrfTokenRepository,
    private val request: HttpServletRequest,
    private val response: HttpServletResponse,
) : SessionGateway {
    private val logoutHandler = SecurityContextLogoutHandler().apply { setSecurityContextRepository(contextRepository) }
    private val clearSessionCookie = CookieClearingLogoutHandler("JSESSIONID")

    override fun start(email: String, password: String) {
        val actor = try {
            manager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(email, password))
        } catch (_: BadCredentialsException) {
            throw InvalidCredentials()
        }
        rotation.onAuthentication(actor, request, response)
        val context = SecurityContextHolder.createEmptyContext()
        context.authentication = actor
        SecurityContextHolder.setContext(context)
        contextRepository.saveContext(context, request, response)
    }

    override fun end() {
        val actor = SecurityContextHolder.getContext().authentication
        csrf.saveToken(null, request, response)
        logoutHandler.logout(request, response, actor)
        clearSessionCookie.logout(request, response, actor)
    }
}
