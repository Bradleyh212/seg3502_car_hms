package ca.uottawa.seg3102.carhms.infrastructure.services

import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import java.net.ConnectException
import java.net.UnknownHostException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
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
        return readProviderResponse(mapper, response.statusCode(), response.body())
    }
}


// Provider-controlled messages, URLs and response bodies are never logged.
internal class ProviderResponseException(
    val status: Int,
    val providerCode: Int? = null,
) : IllegalStateException("HTTP $status" + (providerCode?.let { ", code fournisseur $it" } ?: ""))

internal fun readProviderResponse(mapper: ObjectMapper, status: Int, body: String): JsonNode {
    if (status != 200) throw ProviderResponseException(status)
    val json = mapper.readTree(body)
    if (json == null || !json.isObject || json.has("error")) {
        val code = json?.path("error")?.path("code")?.takeIf { it.isIntegralNumber && it.canConvertToInt() }?.intValue()
        throw ProviderResponseException(status, code)
    }
    return json
}

internal fun Exception.safeProviderDiagnostic(): String = when (this) {
    is ProviderResponseException -> message.orEmpty()
    is HttpTimeoutException -> "délai de connexion ou de réponse dépassé"
    is UnknownHostException -> "résolution DNS impossible"
    is ConnectException -> "connexion impossible"
    is JsonProcessingException -> "JSON fournisseur invalide"
    else -> javaClass.simpleName
}
