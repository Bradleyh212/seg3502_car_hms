package ca.uottawa.seg3102.carhms.infrastructure.security

import ca.uottawa.seg3102.carhms.application.usecases.AccountSessions
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.http.HttpStatus
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.web.bind.annotation.*

internal data class LoginBody(val email: String, val password: String)

@RestController
@RequestMapping("/api/auth")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
internal class SessionController(private val accounts: AccountSessions) {
    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun csrf(token: CsrfToken) {
        token.token
    }

    @PostMapping("/login")
    fun login(@RequestBody body: LoginBody) = accounts.signIn(body.email, body.password)

    @GetMapping("/me")
    fun me() = accounts.current()

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun logout() = accounts.signOut()
}
