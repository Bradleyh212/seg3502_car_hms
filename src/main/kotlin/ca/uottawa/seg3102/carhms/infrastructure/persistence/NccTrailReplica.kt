package ca.uottawa.seg3102.carhms.infrastructure.persistence

import ca.uottawa.seg3102.carhms.application.usecases.TrailGeography
import ca.uottawa.seg3102.carhms.application.usecases.TrailGeometryReader
import ca.uottawa.seg3102.carhms.infrastructure.services.NccRefresh
import ca.uottawa.seg3102.carhms.infrastructure.services.NccTrail
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

@Component
internal class NccTrailReplica(private val jdbc: JdbcTemplate, private val mapper: ObjectMapper) : TrailGeometryReader {
    override fun geometry(trailId: String): TrailGeography? =
        jdbc.query("select geometry::text from trails where id = ?", { rs, _ ->
            rs.getString(1)?.let { mapper.readValue(it, TrailGeography::class.java) }
        }, trailId).firstOrNull()

    fun status(updated: Boolean): NccRefresh = jdbc.query(
        "select last_success_at, feature_count from trail_replication where source = 'NCC'",
        { rs, _ -> NccRefresh(updated, rs.getInt(2), rs.getObject(1, OffsetDateTime::class.java).toInstant()) },
    ).firstOrNull() ?: NccRefresh(false, 0, null)

    fun activeHikingGeometries(): Map<String, TrailGeography> =
        jdbc.query(
            """select id, geometry::text from trails
               where source = 'NCC' and in_capital_region and allows_hiking and geometry is not null
                 and exists (select 1 from trail_replication where source = 'NCC')""",
            { rs, _ -> rs.getString(1) to mapper.readValue(rs.getString(2), TrailGeography::class.java) },
        ).toMap()

    // Call only in the transaction which reads or replaces the snapshot.
    fun lockSnapshot() {
        jdbc.queryForObject("select 1 from pg_advisory_xact_lock(35403101)", Int::class.javaObjectType)
    }

    @Transactional
    fun replace(trails: List<NccTrail>, started: Instant): NccRefresh {
        require(trails.isNotEmpty())
        lockSnapshot()
        val previousSnapshot = jdbc.query(
            "select snapshot_started_at from trail_replication where source = 'NCC'",
            { rs, _ -> rs.getObject(1, OffsetDateTime::class.java).toInstant() },
        ).firstOrNull()
        if (previousSnapshot?.isAfter(started) == true) return status(false)
        val stamp = started.atOffset(ZoneOffset.UTC)
        jdbc.update("update trails set allows_hiking = false where source = 'NCC'")
        jdbc.batchUpdate(
            """insert into trails (id, name, difficulty, start_location, in_capital_region, allows_hiking,
                   season_opens, season_closes, source, replicated_at, surface, published_season, sector,
                   zone, parking_available, geometry)
               values (?, ?, ?, '', true, true, null, null, 'NCC', ?, ?, ?, ?, ?, ?, cast(? as jsonb))
               on conflict (id) do update set name = excluded.name, difficulty = excluded.difficulty,
                 allows_hiking = true, replicated_at = excluded.replicated_at, surface = excluded.surface,
                 published_season = excluded.published_season, sector = excluded.sector, zone = excluded.zone,
                 parking_available = excluded.parking_available, geometry = excluded.geometry
               where trails.source = 'NCC'""",
            trails.map { trail ->
                arrayOf<Any?>("NCC-${trail.id}", trail.name ?: "Segment CCN ${trail.id}", trail.difficulty?.name,
                    stamp, trail.surface, trail.season, trail.sector, trail.portfolio, trail.parking,
                    trail.geography?.let(mapper::writeValueAsString))
            },
        )
        jdbc.update(
            """insert into trail_replication (source, snapshot_started_at, last_success_at, feature_count)
               values ('NCC', ?, clock_timestamp(), ?)
               on conflict (source) do update set snapshot_started_at = excluded.snapshot_started_at,
                 last_success_at = excluded.last_success_at, feature_count = excluded.feature_count""",
            stamp, trails.size,
        )
        return status(true)
    }
}
