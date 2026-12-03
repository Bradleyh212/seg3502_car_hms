package ca.uottawa.seg3102.carhms.infrastructure.persistence

import ca.uottawa.seg3102.carhms.application.dtos.RegistrationStatus
import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.usecases.GeoPoint
import ca.uottawa.seg3102.carhms.application.usecases.HikeRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikeRegistrationRecord
import ca.uottawa.seg3102.carhms.application.usecases.HikeState
import ca.uottawa.seg3102.carhms.application.usecases.TrailRecord
import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.io.Serializable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

@Entity
@Table(name = "trails")
internal class TrailEntity(
    @Id var id: String,
    var name: String,
    @Enumerated(EnumType.STRING) var difficulty: TrailDifficulty?,
    var startLocation: String,
    @Column(name = "in_capital_region") var inCapitalRegion: Boolean,
    var allowsHiking: Boolean,
    var seasonOpens: LocalDate?,
    var seasonCloses: LocalDate?,
    var source: String,
    var sourceUpdatedAt: Instant?,
    var replicatedAt: Instant,
    var publishedSeason: String?,
    var surface: String?,
    var sector: String?,
    var zone: String?,
    var parkingAvailable: Boolean?,
) {
    fun toRecord() = TrailRecord(id, name, difficulty, startLocation, inCapitalRegion, allowsHiking, seasonOpens, seasonCloses,
        publishedSeason, surface, sector, zone, parkingAvailable,
    )
}

@Entity
@Table(name = "hikes")
internal class HikeEntity(
    @Id var id: UUID,
    var title: String,
    var description: String,
    var trailId: String,
    var organizerEmail: String,
    var startsAt: Instant,
    var startsOffsetSeconds: Int,
    var durationSeconds: Long,
    var durationNanos: Int,
    var registrationDeadline: Instant,
    var deadlineOffsetSeconds: Int,
    var capacity: Int,
    @Enumerated(EnumType.STRING) var state: HikeState,
    var cancellationReason: String?,
    var changedBy: String?,
    var meetingLatitude: Double?,
    var meetingLongitude: Double?,
) {
    constructor(hike: HikeRecord) : this(
        hike.id, hike.title, hike.description, hike.trailId, hike.organizerEmail.lowercase(),
        hike.startsAt.toInstant(), hike.startsAt.offset.totalSeconds,
        hike.expectedDuration.seconds, hike.expectedDuration.nano,
        hike.registrationDeadline.toInstant(), hike.registrationDeadline.offset.totalSeconds,
        hike.capacity, hike.state, hike.cancellationReason, hike.changedBy,
        hike.meetingPoint?.latitude, hike.meetingPoint?.longitude,
    )

    fun toRecord() = HikeRecord(
        id, title, description, trailId, organizerEmail, startsAt.atOffset(ZoneOffset.ofTotalSeconds(startsOffsetSeconds)),
        Duration.ofSeconds(durationSeconds, durationNanos.toLong()),
        registrationDeadline.atOffset(ZoneOffset.ofTotalSeconds(deadlineOffsetSeconds)),
        capacity, state, cancellationReason, changedBy,
        meetingLatitude?.let { GeoPoint(it, checkNotNull(meetingLongitude)) },
    )
}

@Embeddable
internal data class RegistrationId(var hikeId: UUID, var hikerEmail: String) : Serializable

@Entity
@Table(name = "hike_registrations")
internal class RegistrationEntity(
    @EmbeddedId var id: RegistrationId,
    var registeredAt: Instant,
    var registeredOffsetSeconds: Int,
    var queueOrder: Long,
    @Enumerated(EnumType.STRING) var status: RegistrationStatus,
    var changedBy: String?,
) {
    constructor(registration: HikeRegistrationRecord, queueOrder: Long) : this(
        RegistrationId(registration.hikeId, registration.hikerEmail.lowercase()),
        registration.registeredAt.toInstant(), registration.registeredAt.offset.totalSeconds,
        queueOrder, registration.status, registration.changedBy,
    )

    fun toRecord() = HikeRegistrationRecord(
        id.hikeId, id.hikerEmail, registeredAt.atOffset(ZoneOffset.ofTotalSeconds(registeredOffsetSeconds)), status, changedBy,
    )
}
