package io.smileinspector.keycloak.integration.backend.client

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import io.smileinspector.keycloak.config.ExtensionConfig
import io.smileinspector.keycloak.integration.backend.dto.ErrorResponse
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets

class BackendHttpClient(
    private val config: ExtensionConfig,
    private val tokenProvider: BackendServiceTokenProvider,
) {

    private val objectMapper: ObjectMapper = ObjectMapper()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

    private val httpClient: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(config.connectTimeout).build()
    }

    fun <T : Any> post(path: String, body: Any, responseType: Class<T>): T {
        val payload = objectMapper.writeValueAsBytes(body)
        val request = newRequest(path)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofByteArray(payload))
            .build()
        return send(request, path, responseType)
    }

    fun <T : Any> get(path: String, query: Map<String, String>, responseType: Class<T>): T {
        val request = newRequest(path, query).GET().build()
        return send(request, path, responseType)
    }

    private fun newRequest(path: String, query: Map<String, String> = emptyMap()): HttpRequest.Builder =
        HttpRequest.newBuilder()
            .uri(URI.create(config.requireUmsBaseUrl().trimEnd('/') + path + queryString(query)))
            .timeout(config.requestTimeout)
            .header("Accept", "application/json")
            .header("Authorization", "Bearer ${tokenProvider.currentToken()}")

    private fun <T : Any> send(request: HttpRequest, path: String, responseType: Class<T>): T {
        val response = try {
            httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        } catch (e: Exception) {
            throw BackendClientException("Call to $path failed", cause = e)
        }

        if (response.statusCode() !in 200..299) {
            val error = runCatching { objectMapper.readValue(response.body(), ErrorResponse::class.java) }.getOrNull()
            throw BackendClientException(
                "Call to $path returned ${response.statusCode()}",
                statusCode = response.statusCode(),
                responseBody = response.body(),
                errorCode = error?.code,
                limit = error?.limit,
            )
        }

        return try {
            objectMapper.readValue(response.body(), responseType)
        } catch (e: Exception) {
            throw BackendClientException("Response from $path could not be parsed", cause = e)
        }
    }

    private fun queryString(query: Map<String, String>): String =
        if (query.isEmpty()) {
            ""
        } else {
            query.entries.joinToString("&", prefix = "?") { (k, v) ->
                "${encode(k)}=${encode(v)}"
            }
        }

    private fun encode(value: String) = URLEncoder.encode(value, StandardCharsets.UTF_8)
}
