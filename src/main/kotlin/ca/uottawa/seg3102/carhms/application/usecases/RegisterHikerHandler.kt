package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.MembershipStatus
import ca.uottawa.seg3102.carhms.application.dtos.queries.RegisterHikerRequest
import java.time.Clock
import java.time.Period

class RegisterHikerHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
    private val clock: Clock = Clock.systemDefaultZone(),
) : RegisterHiker {
    override fun registerHiker(request: RegisterHikerRequest) {
        val email = request.email.trim().lowercase()
        if (!EMAIL.matches(email)) reject("Le courriel n’est pas valide")
        if (!request.liabilityWaiverAccepted) reject("La décharge doit être acceptée")
        if (request.details.name.isBlank() || request.details.phoneNumber.isBlank() || request.details.homeAddress.isBlank()) {
            reject("Les renseignements personnels sont incomplets")
        }
        if (request.details.emergencyContact.name.isBlank() || request.details.emergencyContact.phoneNumber.isBlank()) {
            reject("Le contact d’urgence doit avoir un nom et un téléphone")
        }
        val age = Period.between(request.details.dateOfBirth, clock.instant().atZone(clock.zone).toLocalDate()).years
        if (age < 0) reject("La date de naissance ne peut pas être future")
        if (age < 18 && request.legalGuardianName.isNullOrBlank()) {
            reject("Le nom du tuteur légal est obligatoire pour un mineur")
        }
        val invitation = repository.findInvitation(request.invitationCode)
            ?: reject("Le code d’invitation est invalide")
        if (invitation.consumedBy != null) reject("Le code d’invitation a déjà été consommé")
        if (repository.findHiker(email) != null || repository.findCredential(email) != null) {
            reject("Un compte existe déjà pour ce courriel")
        }
        val passwordHash = try {
            authentication.preparePassword(email, request.password)
        } catch (failure: IllegalArgumentException) {
            throw CommandRejectedException(failure.message ?: "Le mot de passe est invalide")
        }

        repository.transaction {
            if (repository.findHiker(email) != null || repository.findCredential(email) != null) {
                reject("Un compte existe déjà pour ce courriel")
            }
            val currentInvitation = repository.findInvitation(request.invitationCode)
            if (currentInvitation == null || currentInvitation.consumedBy != null) {
                reject("Le code d’invitation n’est plus disponible")
            }
            repository.saveHiker(
                HikerRecord(
                    email = email,
                    details = request.details,
                    membershipStatus = MembershipStatus.ACTIVE,
                    legalGuardianName = request.legalGuardianName?.trim()?.takeIf(String::isNotEmpty),
                ),
            )
            repository.saveCredential(email, passwordHash)
            repository.consumeInvitation(request.invitationCode, email)
        }
    }

    private fun reject(message: String): Nothing = throw CommandRejectedException(message)

    companion object {
        private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    }
}
