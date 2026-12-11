package io.smileinspector.keycloak.desktop

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import io.smileinspector.keycloak.config.ExtensionConfig
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.util.Base64

data class DesktopTokens(val refreshToken: String, val email: String)

class DesktopTokenExchangeException(message: String) : RuntimeException(message)

class DesktopTokenExchange(private val config: ExtensionConfig) {

    private val httpClient: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(config.connectTimeout).build()
    }

    fun exchange(
        tokenUrl: String,
        clientId: String,
        code: String,
        redirectUri: String,
        codeVerifier: String,
    ): DesktopTokens {
        val body = listOf(
            "grant_type" to "authorization_code",
            "client_id" to clientId,
            "code" to code,
            "redirect_uri" to redirectUri,
            "code_verifier" to codeVerifier,
        ).joinToString("&") { (name, value) ->
            "$name=${URLEncoder.encode(value, StandardCharsets.UTF_8)}"
        }

        val request = HttpRequest.newBuilder(URI.create(tokenUrl))
            .timeout(config.requestTimeout)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .build()

        val response = try {
            httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
        } catch (cause: Exception) {
            throw DesktopTokenExchangeException("the token request failed: ${cause.message}")
        }

        if (response.statusCode() !in 200..299) {
            throw DesktopTokenExchangeException(
                "keycloak returned ${response.statusCode()} for the code exchange: ${response.body()}",
            )
        }

        val payload = objectMapper.readTree(response.body())
        val refreshToken = payload.path("refresh_token").asText(null)
            ?: throw DesktopTokenExchangeException("the token response carried no refresh_token")
        val email = emailFromIdToken(payload.path("id_token").asText(""))
            ?: throw DesktopTokenExchangeException("the id_token carried no email claim")

        return DesktopTokens(refreshToken, email)
    }

    companion object {

        private val objectMapper: ObjectMapper = ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

        fun emailFromIdToken(idToken: String): String? = runCatching {
            val payload = idToken.split('.').getOrNull(1) ?: return null
            objectMapper.readTree(Base64.getUrlDecoder().decode(payload)).path("email").asText(null)
        }.getOrNull()
    }
}
