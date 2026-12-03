package ca.uottawa.seg3102.carhms.infrastructure.services

import ca.uottawa.seg3102.carhms.application.dtos.TrailDifficulty
import ca.uottawa.seg3102.carhms.application.usecases.CommandRejectedException
import ca.uottawa.seg3102.carhms.application.usecases.GeoPoint
import com.fasterxml.jackson.databind.ObjectMapper
import java.net.http.HttpTimeoutException
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProviderAdaptersTest {
    private val json = ObjectMapper()
    private val date = LocalDate.parse("2027-06-10")
    private val point = GeoPoint(45.412, -75.781)

    @Test
    fun projectsNccSnapshotAndPreservesUnknownParking() {
        val snapshot = NccSnapshot { parameters ->
            assertEquals("HIKING = 'Y'", parameters["where"])
            if ("returnIdsOnly" in parameters) json.readTree("""{"objectIds":[17]}""")
            else {
                assertEquals("4326", parameters["outSR"])
                assertFalse(parameters.getValue("outFields").split(",").contains("NCC_PRIVATE"))
                javaClass.getResourceAsStream("/providers/ncc-page.json")!!.use { json.readTree(it) }
            }
        }.fetch().single()
        assertEquals(17L, snapshot.id)
        assertEquals("Sentier de vérification", snapshot.name)
        assertEquals(TrailDifficulty.EASY, snapshot.difficulty)
        assertNull(snapshot.parking)
        assertEquals(point, snapshot.geography?.lines?.first()?.first())
        assertEquals(2, snapshot.geography?.lines?.size)
    }

    @Test
    fun acceptsMostDifficultCodePublishedByNcc() {
        val trail = NccSnapshot { params ->
            if ("returnIdsOnly" in params) json.readTree("""{"objectIds":[17]}""")
            else javaClass.getResource("/providers/ncc-page.json")!!.readText()
                .replace("Easy / Facile", "Most Difficult / Très difficile").let(json::readTree)
        }.fetch().single()
        assertEquals(TrailDifficulty.VERY_DIFFICULT, trail.difficulty)
    }

    @Test
    fun arcGisErrorsExposeCodesButNotProviderStrings() {
        val response = assertFailsWith<ProviderResponseException> {
            readProviderResponse(json, 200, """{"error":{"code":400,"details":["provider-controlled-details"]}}""")
        }
        assertEquals("HTTP 200, code fournisseur 400", response.safeProviderDiagnostic())
        assertFalse(response.safeProviderDiagnostic().contains("provider-controlled-details"))
        assertEquals(503, assertFailsWith<ProviderResponseException> {
            readProviderResponse(json, 503, "untrusted response")
        }.status)
    }

    @Test
    fun rejectsPartialAndEmptyNccSnapshots() {
        val partial = NccSnapshot { params ->
            if ("returnIdsOnly" in params) json.readTree("""{"objectIds":[17,18]}""")
            else javaClass.getResourceAsStream("/providers/ncc-page.json")!!.use { json.readTree(it) }
        }
        assertFailsWith<IllegalStateException> { partial.fetch() }
        assertFailsWith<IllegalStateException> { NccSnapshot { json.readTree("""{"objectIds":[]}""") }.fetch() }
    }

    @Test
    fun requestsActualLocationAndReadsWeatherAlerts() {
        val adapter = OpenMeteoForecast { params ->
            assertEquals("-75.781", params["longitude"])
            assertEquals("45.412", params["latitude"])
            assertEquals(date.toString(), params["start_date"])
            assertEquals("America/Toronto", params["timezone"])
            json.readTree("""{"daily":{"time":["2027-06-10"],"weather_code":[95],"wind_gusts_10m_max":[72]}}""")
        }
        assertTrue(adapter.forecast(point, date)?.contains("Orage, rafales") == true)
    }

    @Test
    fun weatherTimeoutUnavailableAndMalformedResponsesAreAbsent() {
        assertNull(OpenMeteoForecast { throw HttpTimeoutException("simulation") }.forecast(point, date))
        assertNull(OpenMeteoForecast { json.readTree("""{"daily":{"time":[]}}""") }.forecast(point, date))
        assertNull(OpenMeteoForecast { json.readTree("""{"daily":{"time":["2027-06-10"],"weather_code":["95"]}}""") }.forecast(point, date))
        assertNull(OpenMeteoForecast { json.readTree("invalid json") }.forecast(point, date))
    }

    @Test
    fun coordinatesRejectInvalidRangesAndNonFiniteValues() {
        assertEquals(180.0, GeoPoint(-90.0, 180.0).longitude)
        assertFailsWith<CommandRejectedException> { GeoPoint(90.01, 0.0) }
        assertFailsWith<CommandRejectedException> { GeoPoint(0.0, -180.01) }
        assertFailsWith<CommandRejectedException> { GeoPoint(Double.NaN, 0.0) }
    }
}
