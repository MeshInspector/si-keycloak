package io.smileinspector.keycloak.config

import java.time.Duration
import org.keycloak.Config

data class ExtensionConfig(
    val umsBaseUrl: String?,
    val umsApiToken: String?,
    val umsServiceClientId: String?,
    val umsServiceClientSecret: String?,
    val connectTimeout: Duration,
    val requestTimeout: Duration,
    val authApiBaseUrl: String? = null,
    val authConnectTimeout: Duration = Duration.ofMillis(DEFAULT_CONNECT_TIMEOUT_MS),
    val authRequestTimeout: Duration = Duration.ofMillis(DEFAULT_REQUEST_TIMEOUT_MS),
    val keycloakBaseUrl: String? = null,
    val webAppUrl: String? = null,
    val desktopCallbackSchemes: List<String> = DEFAULT_DESKTOP_CALLBACK_SCHEMES,
) {

    fun requireUmsBaseUrl(): String = requireNotNull(umsBaseUrl) {
        "The ums api base url is not configured; set $ENV_UMS_BASE_URL"
    }

    fun requireAuthApiBaseUrl(): String = requireNotNull(authApiBaseUrl) {
        "The auth api base url is not configured; set $ENV_AUTH_API_BASE_URL"
    }

    companion object {

        const val ENV_UMS_BASE_URL = "SI_UMS_BASE_URL"

        const val ENV_UMS_API_TOKEN = "SI_UMS_API_TOKEN"

        const val ENV_UMS_SERVICE_CLIENT_ID = "SI_UMS_SERVICE_CLIENT_ID"

        const val ENV_UMS_SERVICE_CLIENT_SECRET = "SI_UMS_SERVICE_CLIENT_SECRET"

        const val ENV_CONNECT_TIMEOUT_MS = "SI_UMS_CONNECT_TIMEOUT_MS"

        const val ENV_REQUEST_TIMEOUT_MS = "SI_UMS_REQUEST_TIMEOUT_MS"

        const val ENV_AUTH_API_BASE_URL = "SI_AUTH_API_BASE_URL"

        const val ENV_AUTH_CONNECT_TIMEOUT_MS = "SI_AUTH_API_CONNECT_TIMEOUT_MS"

        const val ENV_AUTH_REQUEST_TIMEOUT_MS = "SI_AUTH_API_REQUEST_TIMEOUT_MS"

        const val ENV_KEYCLOAK_BASE_URL = "SI_KEYCLOAK_BASE_URL"

        const val ENV_WEB_APP_URL = "SI_WEB_APP_URL"

        const val ENV_DESKTOP_CALLBACK_SCHEMES = "SI_DESKTOP_CALLBACK_SCHEMES"

        val DEFAULT_DESKTOP_CALLBACK_SCHEMES = listOf(
            "smileinspector://",
            "smileviewer://",
            "meshinspector://",
        )

        private const val DEFAULT_CONNECT_TIMEOUT_MS = 2_000L

        private const val DEFAULT_REQUEST_TIMEOUT_MS = 10_000L

        fun from(scope: Config.Scope): ExtensionConfig = ExtensionConfig(
            umsBaseUrl = resolve(scope, "ums-base-url", ENV_UMS_BASE_URL),
            umsApiToken = resolve(scope, "ums-api-token", ENV_UMS_API_TOKEN),
            umsServiceClientId = resolve(scope, "ums-service-client-id", ENV_UMS_SERVICE_CLIENT_ID),
            umsServiceClientSecret = resolve(scope, "ums-service-client-secret", ENV_UMS_SERVICE_CLIENT_SECRET),
            connectTimeout = duration(scope, "connect-timeout-ms", ENV_CONNECT_TIMEOUT_MS, DEFAULT_CONNECT_TIMEOUT_MS),
            requestTimeout = duration(scope, "request-timeout-ms", ENV_REQUEST_TIMEOUT_MS, DEFAULT_REQUEST_TIMEOUT_MS),
            authApiBaseUrl = resolve(scope, "auth-api-base-url", ENV_AUTH_API_BASE_URL),
            authConnectTimeout = duration(
                scope,
                "auth-api-connect-timeout-ms",
                ENV_AUTH_CONNECT_TIMEOUT_MS,
                DEFAULT_CONNECT_TIMEOUT_MS,
            ),
            authRequestTimeout = duration(
                scope,
                "auth-api-request-timeout-ms",
                ENV_AUTH_REQUEST_TIMEOUT_MS,
                DEFAULT_REQUEST_TIMEOUT_MS,
            ),
            keycloakBaseUrl = resolve(scope, "keycloak-base-url", ENV_KEYCLOAK_BASE_URL),
            webAppUrl = resolve(scope, "web-app-url", ENV_WEB_APP_URL),
            desktopCallbackSchemes = resolve(scope, "desktop-callback-schemes", ENV_DESKTOP_CALLBACK_SCHEMES)
                ?.split(' ', ',')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: DEFAULT_DESKTOP_CALLBACK_SCHEMES,
        )

        private fun resolve(scope: Config.Scope, key: String, env: String): String? =
            (scope.get(key) ?: System.getenv(env))?.takeIf { it.isNotBlank() }

        private fun duration(scope: Config.Scope, key: String, env: String, defaultMs: Long): Duration =
            Duration.ofMillis(resolve(scope, key, env)?.toLongOrNull() ?: defaultMs)
    }
}
