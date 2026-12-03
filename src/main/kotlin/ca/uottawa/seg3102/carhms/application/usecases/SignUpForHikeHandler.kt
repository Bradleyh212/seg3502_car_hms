package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.MembershipStatus
import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.SignUpStatus
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.SignUpForHikeRequest
import ca.uottawa.seg3102.carhms.application.dtos.results.SignUpResult
import java.time.Clock
import java.util.UUID

class SignUpForHikeHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
    private val email: HmsEmailGateway,
    private val events: HmsEventPublisher,
    private val clock: Clock = Clock.system(CAR_HMS_BUSINESS_ZONE),
) : SignUpForHike {
    override fun signUpForHike(request: SignUpForHikeRequest): SignUpResult {
        val actor = authentication.authenticatedEmail()
        if (actor == null || !actor.equals(request.hikerEmail, ignoreCase = true) || HmsRole.HIKER !in authentication.roles(actor)) {
            reject("L’inscription exige une identité de randonneur authentifiée")
        }
        val (hike, result, becameFull) = repository.transaction {
            val hiker = repository.findHiker(request.hikerEmail) ?: reject("Randonneur introuvable")
            if (hiker.membershipStatus != MembershipStatus.ACTIVE) reject("L’adhésion doit être active")
            val hike = repository.findHike(request.hikeId) ?: reject("Randonnée introuvable")
            if (hike.state !in setOf(HikeState.OPEN, HikeState.FULL)) reject("Cette randonnée n’accepte plus les inscriptions")
            val now = clock.instant().atZone(CAR_HMS_BUSINESS_ZONE).toOffsetDateTime()
            if (!now.toInstant().isBefore(hike.registrationDeadline.toInstant())) reject("La date limite d’inscription est passée")
            val trail = repository.findTrail(hike.trailId) ?: reject("Sentier introuvable")
            if (!trail.allowsHiking || !isEligible(hiker.details.skillLevel, trail.difficulty)) reject("La difficulté dépasse l’admissibilité du randonneur")
            val existing = repository.findRegistration(hike.id, hiker.email)
            if (existing != null && existing.status != RegistrationStatus.CANCELLED) reject("Le randonneur possède déjà une inscription active")
            val registrations = repository.registrationsForHike(hike.id)
            val confirmedCount = registrations.count { it.status == RegistrationStatus.CONFIRMED }
            val waitlistCount = registrations.count { it.status == RegistrationStatus.WAITLISTED }
            val (result, becameFull) = if (confirmedCount < hike.capacity && hike.state == HikeState.OPEN) {
                repository.saveRegistration(HikeRegistrationRecord(hike.id, hiker.email, now, RegistrationStatus.CONFIRMED))
                val full = confirmedCount + 1 >= hike.capacity
                if (full) repository.saveHike(hike.copy(state = HikeState.FULL, changedBy = actor))
                SignUpResult(SignUpStatus.CONFIRMED, null) to full
            } else {
                repository.saveRegistration(HikeRegistrationRecord(hike.id, hiker.email, now, RegistrationStatus.WAITLISTED))
                SignUpResult(SignUpStatus.WAITLISTED, waitlistCount + 1) to false
            }
            val subject = if (result.status == SignUpStatus.CONFIRMED) "Inscription confirmée" else "Inscription en liste d’attente"
            val position = result.waitlistPosition?.let { " Position dans la liste d’attente : $it." }.orEmpty()
            email.enqueue("signup:${UUID.randomUUID()}", hiker.email, subject,
                "Votre demande pour «${hike.title}» a été enregistrée.$position")
            SignUpOutcome(hike, result, becameFull)
        }
        if (becameFull) {
            events.publish(HmsEvent("hike", hike.id.toString(), HikeState.OPEN.name, HikeState.FULL.name, actor))
        }
        return result
    }

    private data class SignUpOutcome(
        val hike: HikeRecord,
        val result: SignUpResult,
        val becameFull: Boolean,
    )

    private fun isEligible(skill: ca.uottawa.seg3102.carhms.application.dtos.SkillLevel, difficulty: TrailDifficulty?): Boolean =
        difficulty != null && difficulty.ordinal <= skill.ordinal + 1

    private fun reject(message: String): Nothing = throw CommandRejectedException(message)
}
