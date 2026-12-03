package ca.uottawa.seg3102.carhms.infrastructure.services

import ca.uottawa.seg3102.carhms.application.usecases.GeoPoint
import ca.uottawa.seg3102.carhms.application.usecases.HmsWeatherGateway
import ca.uottawa.seg3102.carhms.application.usecases.TrailGeometryReader
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Primary
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.LocalDate

internal class OpenMeteoForecast(private val query: (Map<String, String>) -> JsonNode) {
    fun forecast(location: GeoPoint, date: LocalDate): String? = try {
        val daily = query(mapOf(
            "latitude" to location.latitude.toString(), "longitude" to location.longitude.toString(),
            "start_date" to date.toString(), "end_date" to date.toString(), "timezone" to "America/Toronto",
            "daily" to "weather_code,wind_gusts_10m_max",
        )).path("daily")
        val dates = daily.path("time")
        val codes = daily.path("weather_code")
        val gusts = daily.path("wind_gusts_10m_max")
        val code = codes.path(0)
        val gust = gusts.path(0)
        if (!dates.isArray || dates.size() != 1 || dates.path(0).asText() != date.toString() ||
            !codes.isArray || codes.size() != 1 || !code.isIntegralNumber ||
            !gusts.isArray || gusts.size() != 1 || !gust.isNumber || gust.asDouble() !in 0.0..350.0
        ) null else description(code.intValue(), gust.asDouble())
    } catch (failure: Exception) {
        if (failure is InterruptedException) Thread.currentThread().interrupt()
        null
    }

    private fun description(code: Int, gust: Double): String? {
        val condition = when (code) {
            0 -> "Ciel dégagé"
            1, 2, 3 -> "Nuages"
            45, 48 -> "Brouillard"
            51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> "Pluie ou bruine"
            71, 73, 75, 77, 85, 86 -> "Neige"
            95, 96, 99 -> "Orage"
            else -> return null
        }
        return if (gust >= 50) "$condition, rafales jusqu’à ${gust.toInt()} km/h" else condition
    }
}

@Component
@Primary
internal class OpenMeteoWeather(
    private val trails: TrailGeometryReader,
    mapper: ObjectMapper,
    @Value("\${CAR_HMS_WEATHER_BASE_URL:https://api.open-meteo.com}") base: String,
    @Value("\${CAR_HMS_WEATHER_CONNECT_TIMEOUT:2s}") connectTimeout: Duration,
    @Value("\${CAR_HMS_WEATHER_REQUEST_TIMEOUT:4s}") requestTimeout: Duration,
) : HmsWeatherGateway {
    private val http = ProviderJson(mapper, connectTimeout, requestTimeout)
    private val forecast = OpenMeteoForecast { http.get(base.trimEnd('/') + "/v1/forecast", it) }
    private val demoOutage = ThreadLocal<Boolean>()

    override fun forecast(trailId: String, date: LocalDate): String? = forecast(trailId, date, null)

    override fun forecast(trailId: String, date: LocalDate, location: GeoPoint?): String? {
        if (demoOutage.get() == true) return null
        val point = location ?: trails.geometry(trailId)?.lines?.firstOrNull()?.firstOrNull() ?: return null
        return forecast.forecast(point, date)
    }

    fun <T> withoutProvider(action: () -> T): T {
        demoOutage.set(true)
        return try { action() } finally { demoOutage.remove() }
    }
}
