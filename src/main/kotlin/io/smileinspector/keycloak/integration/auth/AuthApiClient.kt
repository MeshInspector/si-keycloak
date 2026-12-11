package io.smileinspector.keycloak.integration.auth

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import io.smileinspector.keycloak.config.ExtensionConfig
import io.smileinspector.keycloak.integration.auth.dto.AuthLoginRequest
import io.smileinspector.keycloak.integration.auth.dto.AuthLoginResponse
import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

private const val LOGIN_PATH = "/v1/auth/login"

private const val ACCEPT_HEADER = "Accept"
private const val CONTENT_TYPE_HEADER = "Content-Type"
private const val APPLICATION_JSON = "application/json"

// Without it the auth api tries Keycloak first, which brings the password straight back here.
private const val AUTH_PROVIDER_HEADER = "X-SI-Auth-Provider"
private const val AUTH_PROVIDER_COGNITO = "cognito"

class AuthApiClient(
    private val config: ExtensionConfig,
) {

    private val objectMapper: ObjectMapper = ObjectMapper()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)

    private val httpClient: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(config.authConnectTimeout).build()
    }

    fun login(request: AuthLoginRequest): AuthLoginResponse {
        val httpRequest = HttpRequest.newBuilder()
            .uri(URI.create(config.requireAuthApiBaseUrl().trimEnd('/') + LOGIN_PATH))
            .timeout(config.authRequestTimeout)
            .header(ACCEPT_HEADER, APPLICATION_JSON)
            .header(CONTENT_TYPE_HEADER, APPLICATION_JSON)
            .header(AUTH_PROVIDER_HEADER, AUTH_PROVIDER_COGNITO)
            .POST(HttpRequest.BodyPublishers.ofByteArray(objectMapper.writeValueAsBytes(request)))
            .build()

        val response = try {
            httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString())
        } catch (e: Exception) {
            throw BackendClientException("Call to $LOGIN_PATH failed", cause = e)
        }

        if (response.statusCode() !in 200..299) {
            throw BackendClientException(
                "Call to $LOGIN_PATH returned ${response.statusCode()}",
                statusCode = response.statusCode(),
                responseBody = response.body(),
            )
        }

        return try {
            objectMapper.readValue(response.body(), AuthLoginResponse::class.java)
        } catch (e: Exception) {
            throw BackendClientException("Response from $LOGIN_PATH could not be parsed", cause = e)
        }
    }
}
