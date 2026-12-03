package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.queries.GetHikerForUpdateRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.RegisterOrganizerCertificationRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.UpdateHikerProfileRequest
import ca.uottawa.seg3102.carhms.application.dtos.queries.UpdateMembershipStatusRequest
import ca.uottawa.seg3102.carhms.application.dtos.results.HikerForUpdate

class UpdateHikerHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
    private val events: HmsEventPublisher,
) : UpdateHiker {
    override fun getHikerForUpdate(request: GetHikerForUpdateRequest): HikerForUpdate {
        requireTargetAccess(request.actorEmail, request.hikerEmail)
        val hiker = repository.findHiker(request.hikerEmail) ?: reject("Randonneur introuvable")
        return HikerForUpdate(hiker.email, hiker.details, hiker.membershipStatus, hiker.organizerCertification)
    }

    override fun updateHikerProfile(request: UpdateHikerProfileRequest) {
        requireTargetAccess(request.actorEmail, request.hikerEmail)
        validateDetails(request.details)
        val current = repository.transaction {
            val current = repository.findHiker(request.hikerEmail) ?: reject("Randonneur introuvable")
            repository.saveHiker(current.copy(details = request.details))
            current
        }
        events.publish(HmsEvent("hiker", current.email, "profile", "profile", request.actorEmail))
    }

    override fun updateMembershipStatus(request: UpdateMembershipStatusRequest) {
        requireAdministrator(request.administratorEmail)
        val current = repository.transaction {
            val current = repository.findHiker(request.hikerEmail) ?: reject("Randonneur introuvable")
            repository.saveHiker(current.copy(membershipStatus = request.membershipStatus))
            current
        }
        events.publish(HmsEvent("hiker", current.email, current.membershipStatus.name, request.membershipStatus.name, request.administratorEmail))
    }

    override fun registerOrganizerCertification(request: RegisterOrganizerCertificationRequest) {
        requireAdministrator(request.administratorEmail)
        if (request.certificateNumber.isBlank()) reject("Le numéro du certificat est obligatoire")
        if (request.expiresOn.isBefore(request.issuedOn)) reject("La date d’expiration doit suivre la date de délivrance")
        val certification = ca.uottawa.seg3102.carhms.application.dtos.results.OrganizerCertificationDetails(
            request.certificateNumber.trim(), request.issuedOn, request.expiresOn, request.organizerLevel,
        )
        val current = repository.transaction {
            val current = repository.findHiker(request.hikerEmail) ?: reject("Randonneur introuvable")
            repository.saveHiker(current.copy(organizerCertification = certification))
            current
        }
        events.publish(HmsEvent("hiker", current.email, "non-organizer", "organizer", request.administratorEmail))
    }

    private fun requireTargetAccess(actorEmail: String, targetEmail: String) {
        val authenticated = authentication.authenticatedEmail()
        if (authenticated == null || !authenticated.equals(actorEmail, true)) reject("L’acteur doit être l’identité authentifiée")
        if (actorEmail.equals(targetEmail, true)) {
            if (HmsRole.HIKER !in authentication.roles(actorEmail) && HmsRole.ORGANIZER !in authentication.roles(actorEmail) &&
                HmsRole.ADMINISTRATOR !in authentication.roles(actorEmail)
            ) reject("Un randonneur authentifié est requis")
        } else {
            requireAdministrator(actorEmail)
        }
    }

    private fun requireAdministrator(email: String) {
        val authenticated = authentication.authenticatedEmail()
        if (authenticated == null || !authenticated.equals(email, true) || HmsRole.ADMINISTRATOR !in authentication.roles(email)) {
            reject("Cette modification exige un administrateur authentifié et autorisé")
        }
    }

    private fun validateDetails(details: ca.uottawa.seg3102.carhms.application.dtos.queries.HikerDetails) {
        if (details.name.isBlank() || details.phoneNumber.isBlank() || details.homeAddress.isBlank() ||
            details.emergencyContact.name.isBlank() || details.emergencyContact.phoneNumber.isBlank()
        ) reject("Les renseignements personnels sont incomplets")
    }

    private fun reject(message: String): Nothing = throw CommandRejectedException(message)
}
