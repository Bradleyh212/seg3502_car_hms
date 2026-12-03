package ca.uottawa.seg3102.carhms.infrastructure.security

import ca.uottawa.seg3102.carhms.application.usecases.HikerDirectory
import ca.uottawa.seg3102.carhms.application.usecases.HmsAuthentication
import ca.uottawa.seg3102.carhms.application.usecases.HmsRepository
import ca.uottawa.seg3102.carhms.application.usecases.HmsRole
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component

@Component
internal class SecurityIdentity(private val passwordEncoder: PasswordEncoder) : HmsAuthentication {
    override fun authenticatedEmail(): String? = authenticated()?.name

    override fun roles(email: String): Set<HmsRole> {
        val actor = authenticated() ?: return emptySet()
        if (actor.name != email) return emptySet()
        return HmsRole.entries.filterTo(mutableSetOf()) { role ->
            actor.authorities.any { it.authority == "ROLE_${role.name}" }
        }
    }

    override fun preparePassword(email: String, password: String): String {
        require(password.length >= 12) { "Le mot de passe doit contenir au moins 12 caractères" }
        require(password.toByteArray(Charsets.UTF_8).size <= 72) { "Le mot de passe dépasse la limite de 72 octets" }
        return passwordEncoder.encode(password)
    }

    private fun authenticated() = SecurityContextHolder.getContext().authentication
        ?.takeIf { it.isAuthenticated && it !is AnonymousAuthenticationToken }
}

@Component
internal class HmsUserDetails(
    private val repository: HmsRepository,
    private val directory: HikerDirectory,
) : UserDetailsService {
    override fun loadUserByUsername(username: String): UserDetails {
        val email = username.trim().lowercase()
        val hash = repository.findCredential(email) ?: throw UsernameNotFoundException("Compte introuvable")
        val hiker = repository.findHiker(email) ?: throw UsernameNotFoundException("Compte introuvable")
        val roles = when {
            directory.isAdministrator(email) -> arrayOf(HmsRole.ADMINISTRATOR.name)
            hiker.organizerCertification != null -> arrayOf(HmsRole.HIKER.name, HmsRole.ORGANIZER.name)
            else -> arrayOf(HmsRole.HIKER.name)
        }
        return User.withUsername(email).password(hash).roles(*roles).build()
    }
}
