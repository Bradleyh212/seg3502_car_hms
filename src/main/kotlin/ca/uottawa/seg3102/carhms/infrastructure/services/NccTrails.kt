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
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.time.Instant

internal data class NccTrail(
    val id: Long, val name: String?, val difficulty: TrailDifficulty?, val surface: String?, val season: String?,
    val sector: String?, val portfolio: String?, val parking: Boolean?, val geography: TrailGeography?,
)

internal class NccSnapshot(private val query: (Map<String, String>) -> JsonNode) {
    fun fetch(): List<NccTrail> {
        val ids = objectIds()
        check(ids.isNotEmpty()) { "Instantané CCN vide" }
        val snapshot = ids.sorted().chunked(100).flatMap { batch ->
            val page = query(mapOf(
                "f" to "json", "objectIds" to batch.joinToString(","), "where" to CONDITION,
                "outFields" to "OBJECTID,TRAIL_NAME,TRAIL_NAME_FR,HIKING,NCC_PRIVATE,DIFFICULTY,SURFACE,SEASON,SECTOR,PORTFOLIO,PARKING",
                "returnGeometry" to "true", "outSR" to "4326", "returnZ" to "false", "returnM" to "false",
            ))
            check(!page.path("exceededTransferLimit").asBoolean())
            val features = page.path("features")
            check(features.isArray)
            if (features.any { it.hasNonNull("geometry") }) check(page.path("spatialReference").path("wkid").asInt() == 4326)
            val trails = features.map(::decode)
            check(trails.size == batch.size && trails.map { it.id }.toSet() == batch.toSet()) { "Page CCN incomplète" }
            trails
        }
        check(objectIds() == ids) { "Les identifiants CCN ont changé pendant le téléchargement" }
        return snapshot
    }

    private fun objectIds(): Set<Long> {
        val records = query(mapOf("f" to "json", "where" to CONDITION, "returnIdsOnly" to "true"))
        check(!records.path("exceededTransferLimit").asBoolean())
        val values = records.path("objectIds")
        check(values.isArray && values.all { it.canConvertToLong() && it.isIntegralNumber && it.asLong() > 0 })
        return values.map { it.asLong() }.toSet().also { check(it.size == values.size()) }
    }

    private fun decode(feature: JsonNode): NccTrail {
        val attrs = feature.path("attributes")
        check(attrs.path("HIKING").asText() == "Y" && attrs.path("NCC_PRIVATE").asText() != "Y")
        val id = attrs.path("OBJECTID").takeIf { it.isIntegralNumber && it.canConvertToLong() }?.asLong()
            ?: error("Identifiant CCN manquant")
        return NccTrail(
            id, attrs.metadata("TRAIL_NAME_FR") ?: attrs.metadata("TRAIL_NAME"),
            when (attrs.metadata("DIFFICULTY")?.substringBefore(" / ")) {
                "Easy" -> TrailDifficulty.EASY
                "Moderate", "Intermediate" -> TrailDifficulty.MODERATE
                "Difficult" -> TrailDifficulty.DIFFICULT
                "Very Difficult" -> TrailDifficulty.VERY_DIFFICULT
                else -> null
            },
            attrs.metadata("SURFACE"), attrs.metadata("SEASON"), attrs.metadata("SECTOR"), attrs.metadata("PORTFOLIO"),
            when (attrs.metadata("PARKING")) { "Y" -> true; "N" -> false; else -> null },
            feature.get("geometry")?.takeUnless { it.isNull }?.let { geometry ->
                val paths = geometry.path("paths")
                check(paths.isArray)
                TrailGeography(paths.map { line ->
                    check(line.isArray)
                    line.map { point ->
                        check(point.isArray && point.size() == 2 && point.all { it.isNumber })
                        GeoPoint(point[1].asDouble(), point[0].asDouble())
                    }
                })
            },
        )
    }

    private fun JsonNode.metadata(field: String): String? = get(field)?.takeIf { it.isTextual }?.asText()?.trim()
        ?.takeUnless { it.isBlank() || it.uppercase() in setOf("N/A", "UNKNOWN", "UNKNOWN / INCONNU") }

    private companion object {
        const val CONDITION = "HIKING = 'Y' AND (NCC_PRIVATE IS NULL OR NCC_PRIVATE <> 'Y')"
    }
}

internal data class NccRefresh(val updated: Boolean, val count: Int, val lastSuccessAt: Instant?)

@Component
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
    private val source = NccSnapshot { http.get(layer.trimEnd('/') + "/query", it) }
    private val logger = LoggerFactory.getLogger(javaClass)

    @Synchronized
    fun refresh(): NccRefresh {
        val started = clock.instant()
        return try {
            replica.replace(source.fetch(), started)
        } catch (error: Exception) {
            if (error is InterruptedException) Thread.currentThread().interrupt()
            logger.warn("Actualisation CCN ignorée ({})", error.javaClass.simpleName)
            replica.status(false)
        }
    }

    override fun run(args: ApplicationArguments) { if (onStart) refresh() }
}
