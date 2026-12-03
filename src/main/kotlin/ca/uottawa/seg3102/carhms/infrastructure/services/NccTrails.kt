package ca.uottawa.seg3102.carhms.infrastructure.services

import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.usecases.GeoPoint
import ca.uottawa.seg3102.carhms.application.usecases.TrailGeography
import ca.uottawa.seg3102.carhms.infrastructure.persistence.NccTrailReplica
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

internal data class NccTrail(
    val id: Long, val name: String?, val difficulty: TrailDifficulty?, val surface: String?, val season: String?,
    val sector: String?, val portfolio: String?, val parking: Boolean?, val geography: TrailGeography?,
)

private class NccRefreshException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

internal class NccSnapshot(private val query: (Map<String, String>) -> JsonNode) {
    fun fetch(): List<NccTrail> {
        val ids = objectIds()
        requireSnapshot(ids.isNotEmpty()) { "Instantané CCN vide" }
        val snapshot = ids.sorted().chunked(100).flatMap { batch ->
            val page = query(mapOf(
                "f" to "json", "objectIds" to batch.joinToString(","), "where" to CONDITION,
                "outFields" to "OBJECTID,TRAIL_NAME,TRAIL_NAME_FR,HIKING,DIFFICULTY,SURFACE,SEASON,SECTOR,PORTFOLIO,PARKING",
                "returnGeometry" to "true", "outSR" to "4326", "returnZ" to "false", "returnM" to "false",
            ))
            requireSnapshot(!page.path("exceededTransferLimit").asBoolean()) { "Lot tronqué par ArcGIS" }
            val features = page.path("features")
            requireSnapshot(features.isArray) { "Liste de segments CCN absente" }
            if (features.any { it.hasNonNull("geometry") }) {
                requireSnapshot(page.path("spatialReference").path("wkid").asInt() == 4326) { "Géométrie CCN hors WGS84" }
            }
            val trails = features.map(::decode)
            requireSnapshot(trails.size == batch.size && trails.map { it.id }.toSet() == batch.toSet()) { "Page CCN incomplète" }
            trails
        }
        requireSnapshot(objectIds() == ids) { "Les identifiants CCN ont changé pendant le téléchargement" }
        return snapshot
    }

    private fun objectIds(): Set<Long> {
        val records = query(mapOf("f" to "json", "where" to CONDITION, "returnIdsOnly" to "true"))
        requireSnapshot(!records.path("exceededTransferLimit").asBoolean()) { "Index CCN tronqué par ArcGIS" }
        val values = records.path("objectIds")
        requireSnapshot(values.isArray && values.all { it.canConvertToLong() && it.isIntegralNumber && it.asLong() > 0 }) {
            "Identifiants de l’instantané CCN absents ou invalides"
        }
        return values.map { it.asLong() }.toSet().also { check(it.size == values.size()) { "Identifiants CCN en double" } }
    }

    private fun decode(feature: JsonNode): NccTrail {
        val attrs = feature.path("attributes")
        requireSnapshot(attrs.path("HIKING").asText() == "Y") { "Segment CCN non autorisé à la randonnée" }
        val id = attrs.path("OBJECTID").takeIf { it.isIntegralNumber && it.canConvertToLong() }?.asLong()
            ?: throw NccRefreshException("Identifiant CCN manquant")
        return NccTrail(
            id, attrs.metadata("TRAIL_NAME_FR") ?: attrs.metadata("TRAIL_NAME"),
            when (attrs.metadata("DIFFICULTY")?.substringBefore(" / ")) {
                "Easy" -> TrailDifficulty.EASY
                "Moderate", "Intermediate" -> TrailDifficulty.MODERATE
                "Difficult" -> TrailDifficulty.DIFFICULT
                "Most Difficult", "Very Difficult" -> TrailDifficulty.VERY_DIFFICULT
                else -> null
            },
            attrs.metadata("SURFACE"), attrs.metadata("SEASON"), attrs.metadata("SECTOR"), attrs.metadata("PORTFOLIO"),
            when (attrs.metadata("PARKING")) { "Y" -> true; "N" -> false; else -> null },
            feature.get("geometry")?.takeUnless { it.isNull }?.let { geometry ->
                val paths = geometry.path("paths")
                requireSnapshot(paths.isArray) { "Tracé CCN invalide" }
                TrailGeography(paths.map { line ->
                    requireSnapshot(line.isArray && line.size() >= 2) { "Ligne CCN invalide" }
                    line.map { point ->
                        requireSnapshot(point.isArray && point.size() == 2 && point.all { it.isNumber }) { "Coordonnée CCN invalide" }
                        GeoPoint(point[1].asDouble(), point[0].asDouble())
                    }
                })
            },
        )
    }

    private inline fun requireSnapshot(valid: Boolean, reason: () -> String) {
        if (!valid) throw NccRefreshException(reason())
    }

    private fun JsonNode.metadata(field: String): String? = get(field)?.takeIf { it.isTextual }?.asText()?.trim()
        ?.takeUnless { it.isBlank() || it.uppercase() in setOf("N/A", "UNKNOWN", "UNKNOWN / INCONNU") }

    private companion object {
        // The current public layer exposes hiking permissions but does not publish NCC_PRIVATE.
        const val CONDITION = "HIKING = 'Y'"
    }
}

internal data class NccRefresh(val updated: Boolean, val count: Int, val lastSuccessAt: Instant?)

@Component
@Order(10)
internal class NccTrails(
    private val replica: NccTrailReplica,
    private val clock: Clock,
    mapper: ObjectMapper,
    @Value("\${CAR_HMS_NCC_LAYER_URL:https://services2.arcgis.com/WLyMuW006nKOfa5Z/arcgis/rest/services/NCC_Paths_and_Trails/FeatureServer/1}") layer: String,
    @param:Value("\${CAR_HMS_NCC_IMPORT_ON_START:false}") private val onStart: Boolean,
    @Value("\${CAR_HMS_NCC_CONNECT_TIMEOUT:3s}") connectTimeout: Duration,
    @Value("\${CAR_HMS_NCC_REQUEST_TIMEOUT:15s}") requestTimeout: Duration,
) : ApplicationRunner {
    private val http = ProviderJson(mapper, connectTimeout, requestTimeout)
    private val source = NccSnapshot { parameters ->
        try {
            http.get(layer.trimEnd('/') + "/query", parameters)
        } catch (error: Exception) {
            if (error is InterruptedException) throw error
            val step = if ("returnIdsOnly" in parameters) "index des identifiants" else "lot de segments"
            val diagnostic = error.safeProviderDiagnostic()
            throw NccRefreshException("ArcGIS, $step : $diagnostic", error)
        }
    }
    private val logger = LoggerFactory.getLogger(javaClass)

    @Synchronized
    fun refresh(): NccRefresh {
        val started = clock.instant()
        return try {
            replica.replace(source.fetch(), started)
        } catch (error: Exception) {
            if (error is InterruptedException) Thread.currentThread().interrupt()
            val diagnostic = if (error is NccRefreshException) error.message.orEmpty() else error.safeProviderDiagnostic()
            logger.warn("Actualisation CCN ignorée : {}", diagnostic)
            replica.status(false)
        }
    }

    override fun run(args: ApplicationArguments) { if (onStart) refresh() }
}
