package ca.uottawa.seg3102.carhms.application.usecases

import ca.uottawa.seg3102.carhms.application.dtos.MembershipStatus
import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.results.TrailSummary
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

interface HikerDirectory {
    fun hikers(): List<HikerRecord>
    fun isAdministrator(email: String): Boolean
}

data class HikerListEntry(val email: String, val name: String, val membershipStatus: MembershipStatus, val organizer: Boolean)
data class OrganizerOption(val name: String, val level: ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty)
data class TrailUsage(
    val trail: TrailSummary,
    val from: LocalDate,
    val to: LocalDate,
    val hikes: Int,
    val participants: Int,
    val cancelledHikes: Int,
)

data class HikeListing(
    val hike: HikeRecord,
    val trail: TrailSummary,
    val organizerName: String,
    val remainingPlaces: Int,
    val myRegistration: RegistrationStatus?,
    val canRegister: Boolean,
    val canCancel: Boolean,
)

class ResourceMissing : RuntimeException()
class AccessRejected(message: String = "Cette opération n’est pas autorisée") : CommandRejectedException(message)

class WebQueries(
    private val repository: HmsRepository,
    private val directory: HikerDirectory,
    private val authentication: HmsAuthentication,
    private val clock: Clock,
) {
    fun availableHikes(): List<HikeListing> {
        val actor = requireAny(HmsRole.HIKER)
        return repository.hikes()
            .filter { it.acceptsSignUps() }
            .map { listing(it, actor, HmsRole.HIKER) }
    }

    fun hikeDetails(id: UUID): HikeListing {
        val actor = requireAny(HmsRole.HIKER, HmsRole.ADMINISTRATOR)
        val roles = authentication.roles(actor)
        val hike = repository.findHike(id) ?: throw ResourceMissing()
        val role = when {
            HmsRole.ADMINISTRATOR in roles -> HmsRole.ADMINISTRATOR
            HmsRole.ORGANIZER in roles && hike.organizerEmail == actor -> HmsRole.ORGANIZER
            else -> HmsRole.HIKER
        }
        if (role == HmsRole.HIKER && hike.state !in setOf(HikeState.OPEN, HikeState.FULL) &&
            repository.findRegistration(id, actor) == null
        ) throw ResourceMissing()
        return listing(hike, actor, role)
    }

    fun managedHikes(): List<HikeListing> {
        val actor = requireAny(HmsRole.ORGANIZER, HmsRole.ADMINISTRATOR)
        val admin = HmsRole.ADMINISTRATOR in authentication.roles(actor)
        return repository.hikes().filter { admin || it.organizerEmail == actor }
            .map { listing(it, actor, if (admin) HmsRole.ADMINISTRATOR else HmsRole.ORGANIZER) }
    }

    fun eligibleTrails(date: LocalDate): List<TrailSummary> {
        val actor = requireAny(HmsRole.ORGANIZER)
        val certification = repository.findHiker(actor)?.organizerCertification ?: return emptyList()
        if (date !in certification.issuedOn..certification.expiresOn) return emptyList()
        return repository.trails().filter {
            it.isInCapitalRegion && it.allowsHiking && it.openOn(date) &&
                it.difficulty?.let { level -> level.ordinal <= certification.organizerLevel.ordinal } == true
        }.map { it.summary() }
    }

    fun eligibleOrganizers(trailId: String, date: LocalDate): List<OrganizerOption> {
        requireAny(HmsRole.ORGANIZER, HmsRole.ADMINISTRATOR)
        val trail = repository.findTrail(trailId) ?: throw ResourceMissing()
        if (!trail.isInCapitalRegion || !trail.allowsHiking || !trail.openOn(date)) {
            return emptyList()
        }
        val difficulty = trail.difficulty ?: return emptyList()
        return directory.hikers().mapNotNull { hiker ->
            val certificate = hiker.organizerCertification ?: return@mapNotNull null
            if (date !in certificate.issuedOn..certificate.expiresOn ||
                certificate.organizerLevel.ordinal < difficulty.ordinal
            ) return@mapNotNull null
            OrganizerOption(hiker.details.name, certificate.organizerLevel)
        }
    }

    fun hikers(): List<HikerListEntry> {
        requireAny(HmsRole.ADMINISTRATOR)
        return directory.hikers().map {
            HikerListEntry(it.email, it.details.name, it.membershipStatus, it.organizerCertification != null)
        }
    }

    fun reportTrails(): List<TrailSummary> {
        requireAny(HmsRole.ADMINISTRATOR)
        return repository.trails().map { it.summary() }
    }

    fun trailUsage(trailId: String, from: LocalDate, to: LocalDate): TrailUsage {
        requireAny(HmsRole.ADMINISTRATOR)
        if (from.isAfter(to)) throw CommandRejectedException("La date de fin doit suivre la date de début")
        val trail = repository.findTrail(trailId) ?: throw ResourceMissing()
        val hikes = repository.hikes().filter {
            it.trailId == trailId && it.startsAt.atZoneSameInstant(CAR_HMS_BUSINESS_ZONE).toLocalDate() in from..to
        }
        val cancelled = hikes.count { it.state == HikeState.CANCELLED }
        val participants = hikes.filter { it.state != HikeState.CANCELLED }.sumOf { hike ->
            repository.registrationsForHike(hike.id).count { it.status == RegistrationStatus.CONFIRMED }
        }
        return TrailUsage(trail.summary(), from, to, hikes.size, participants, cancelled)
    }

    private fun requireAny(vararg roles: HmsRole): String {
        val actor = authentication.authenticatedEmail() ?: throw AccessRejected()
        if (authentication.roles(actor).none { it in roles }) throw AccessRejected()
        return actor
    }

    private fun listing(hike: HikeRecord, actor: String, role: HmsRole): HikeListing {
        val trail = checkNotNull(repository.findTrail(hike.trailId))
        val organizer = checkNotNull(repository.findHiker(hike.organizerEmail))
        val registrations = repository.registrationsForHike(hike.id)
        val registration = registrations.firstOrNull { it.hikerEmail == actor }?.status
        val confirmed = registrations.count { it.status == RegistrationStatus.CONFIRMED }
        return HikeListing(
            hike, trail.summary(), organizer.details.name, (hike.capacity - confirmed).coerceAtLeast(0), registration,
            role != HmsRole.ADMINISTRATOR && trail.allowsHiking && trail.difficulty != null && hike.acceptsSignUps() &&
                (registration == null || registration == RegistrationStatus.CANCELLED),
            role != HmsRole.HIKER && hike.state != HikeState.CANCELLED && hike.startsAt.toInstant().isAfter(clock.instant()),
        )
    }

    private fun HikeRecord.acceptsSignUps() =
        state in setOf(HikeState.OPEN, HikeState.FULL) && clock.instant().isBefore(registrationDeadline.toInstant())

    private fun TrailRecord.summary() = TrailSummary(id, name, difficulty, startLocation,
        publishedSeason, surface, sector, zone, parkingAvailable)
}
