package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.SkillLevel
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.dtos.queries.BrowseHikesRequest
import ca.uottawa.seg3102.carhms.application.dtos.results.HikeSummary
import ca.uottawa.seg3102.carhms.application.dtos.results.OrganizerSummary
import ca.uottawa.seg3102.carhms.application.dtos.results.TrailSummary

class BrowseHikesHandler(
    private val repository: HmsRepository,
    private val authentication: HmsAuthentication,
) : BrowseHikes {
    override fun browseHikes(request: BrowseHikesRequest): List<HikeSummary> {
        val hiker = request.hikerEmail?.let { email ->
            if (authentication.authenticatedEmail() != email) {
                throw CommandRejectedException("La recherche personnalisée exige l’identité authentifiée du randonneur")
            }
            repository.findHiker(email)
                ?: throw CommandRejectedException("Randonneur introuvable: $email")
        }

        return repository.hikes()
            .asSequence()
            .filter { it.state == HikeState.OPEN }
            .filter { hike ->
                val trail = repository.findTrail(hike.trailId)
                    ?: throw IllegalStateException("Sentier absent pour la randonnée ${hike.id}")
                request.trailName == null || trail.name.contains(request.trailName, ignoreCase = true)
            }
            .filter { hike ->
                request.date == null || hike.startsAt.atZoneSameInstant(CAR_HMS_BUSINESS_ZONE).toLocalDate() == request.date
            }
            .filter { hike ->
                request.difficulty == null || repository.findTrail(hike.trailId)?.difficulty == request.difficulty
            }
            .sortedBy { it.startsAt }
            .map { hike ->
                val trail = requireNotNull(repository.findTrail(hike.trailId))
                val organizer = repository.findHiker(hike.organizerEmail)
                    ?: throw IllegalStateException("Organisateur absent pour la randonnée ${hike.id}")
                val confirmed = repository.registrationsForHike(hike.id)
                    .count { it.status == ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus.CONFIRMED }
                HikeSummary(
                    hikeId = hike.id,
                    title = hike.title,
                    description = hike.description,
                    trail = TrailSummary(trail.id, trail.name, trail.difficulty, trail.startLocation,
                        trail.publishedSeason, trail.surface, trail.sector, trail.zone, trail.parkingAvailable),
                    organizer = OrganizerSummary(
                        organizer.email,
                        organizer.details.name,
                        organizer.organizerCertification?.organizerLevel ?: trail.difficulty,
                    ),
                    startsAt = hike.startsAt,
                    expectedDuration = hike.expectedDuration,
                    registrationDeadline = hike.registrationDeadline,
                    capacity = hike.capacity,
                    remainingPlaces = (hike.capacity - confirmed).coerceAtLeast(0),
                    matchesHikerSkillLevel = hiker?.let { matches(it.details.skillLevel, trail.difficulty) },
                )
            }
            .toList()
    }

    private fun matches(skill: SkillLevel, difficulty: TrailDifficulty?): Boolean =
        difficulty != null && difficulty.ordinal <= skill.ordinal + 1
}
