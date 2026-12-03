package ca.uottawa.seg3102.carhms.infrastructure.services

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets.UTF_8
import java.time.Duration

internal class ProviderJson(
    private val mapper: ObjectMapper,
    connectTimeout: Duration,
    private val requestTimeout: Duration,
) {
    private val client = HttpClient.newBuilder().connectTimeout(connectTimeout).build()

    fun get(endpoint: String, parameters: Map<String, String>): JsonNode {
        val query = parameters.entries.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, UTF_8)}=${URLEncoder.encode(value, UTF_8)}"
        }
        val request = HttpRequest.newBuilder(URI.create("$endpoint?$query")).timeout(requestTimeout)
            .header("Accept", "application/json").GET().build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == 200) { "Réponse HTTP du fournisseur invalide" }
        val json = mapper.readTree(response.body())
        check(json.isObject && !json.has("error")) { "Réponse du fournisseur invalide" }
        return json
    }
}
