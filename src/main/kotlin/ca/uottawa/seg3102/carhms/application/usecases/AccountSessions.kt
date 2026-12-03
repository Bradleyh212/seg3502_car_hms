package ca.uottawa.seg3102.carhms.application.usecases

data class SessionAccount(val email: String, val roles: Set<HmsRole>)

class InvalidCredentials : RuntimeException()

interface SessionGateway {
    fun start(email: String, password: String)
    fun end()
}

class AccountSessions(
    private val sessions: SessionGateway,
    private val authentication: HmsAuthentication,
) {
    fun signIn(email: String, password: String): SessionAccount {
        val normalizedEmail = email.trim().lowercase()
        if (normalizedEmail.isBlank() || normalizedEmail.length > 254 || password.toByteArray(Charsets.UTF_8).size > 72) {
            throw InvalidCredentials()
        }
        sessions.start(normalizedEmail, password)
        return current()
    }

    fun current(): SessionAccount {
        val email = authentication.authenticatedEmail() ?: throw AccessRejected()
        return SessionAccount(email, authentication.roles(email))
    }

    fun signOut() {
        current()
        sessions.end()
    }
}
