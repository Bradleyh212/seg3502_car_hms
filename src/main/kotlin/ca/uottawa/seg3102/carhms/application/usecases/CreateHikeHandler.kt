package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.queries.CreateHikeRequest
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.util.UUID

class CreateHikeHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
    private val events: HmsEventPublisher,
    private val clock: Clock = Clock.system(CAR_HMS_BUSINESS_ZONE),
) : CreateHike {
    override fun createHike(request: CreateHikeRequest): UUID {
        val actor = authentication.authenticatedEmail()
        if (actor == null || !actor.equals(request.organizerEmail, true) || HmsRole.ORGANIZER !in authentication.roles(actor)) {
            reject("La création exige un organisateur authentifié")
        }
        if (request.title.isBlank()) reject("Le titre est obligatoire")
        if (request.description.isBlank() || request.expectedDuration.isZero || request.expectedDuration.isNegative || request.capacity <= 0) {
            reject("Les informations de la randonnée sont invalides")
        }
        if (!request.registrationDeadline.isBefore(request.startsAt) ||
            Duration.between(request.registrationDeadline, request.startsAt) > Duration.ofDays(14)
        ) reject("La date limite doit précéder le début d’au plus deux semaines")

        val hike = repository.transaction {
            val trail = repository.findTrail(request.trailId) ?: reject("Le sentier n’existe pas dans les données CCN")
            if (!trail.isInCapitalRegion) reject("Le sentier doit se trouver dans la région de la capitale nationale")
            if (!trail.allowsHiking) reject("La randonnée n’est pas autorisée sur ce sentier")
            val hikeDate = request.startsAt.atZoneSameInstant(CAR_HMS_BUSINESS_ZONE).toLocalDate()
            if (!trail.openOn(hikeDate)) {
                reject("La date est hors de la saison d’ouverture du sentier")
            }
            val organizer = repository.findHiker(actor) ?: reject("Le profil de l’organisateur est introuvable")
            val certification = organizer.organizerCertification ?: reject("La certification d’organisateur est absente")
            if (hikeDate.isBefore(certification.issuedOn) || hikeDate.isAfter(certification.expiresOn)) {
                reject("La certification n’est pas valide à la date de la randonnée")
            }
            val difficulty = trail.difficulty ?: reject("La difficulté officielle du sentier n’est pas connue")
            if (certification.organizerLevel.ordinal < difficulty.ordinal) {
                reject("Le niveau d’organisateur est inférieur à la difficulté du sentier")
            }

            HikeRecord(
                id = UUID.randomUUID(),
                title = request.title.trim(),
                description = request.description.trim(),
                trailId = trail.id,
                organizerEmail = actor,
                startsAt = request.startsAt,
                expectedDuration = request.expectedDuration,
                registrationDeadline = request.registrationDeadline,
                capacity = request.capacity,
                state = HikeState.OPEN,
                changedBy = actor,
                meetingPoint = request.meetingPoint,
            ).also(repository::saveHike)
        }
        events.publish(HmsEvent("hike", hike.id.toString(), null, HikeState.OPEN.name, actor))
        return hike.id
    }

    private fun reject(message: String): Nothing = throw CommandRejectedException(message)
}
