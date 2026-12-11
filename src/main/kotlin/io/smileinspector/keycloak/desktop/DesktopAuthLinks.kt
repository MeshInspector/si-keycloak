package io.smileinspector.keycloak.desktop

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object DesktopAuthLinks {

    const val SCOPE = "openid profile email offline_access"

    fun redirectUri(baseUrl: String, realm: String): String =
        "${realmRoot(baseUrl, realm)}/desktop-auth/callback"

    fun logoutUrl(baseUrl: String, realm: String): String =
        "${realmRoot(baseUrl, realm)}/protocol/openid-connect/logout"

    fun tokenUrl(baseUrl: String, realm: String): String =
        "${realmRoot(baseUrl, realm)}/protocol/openid-connect/token"

    fun authorizationUrl(
        baseUrl: String,
        realm: String,
        clientId: String,
        redirectUri: String,
        state: String,
        codeChallenge: String,
    ): String = buildString {
        append(realmRoot(baseUrl, realm))
        append("/protocol/openid-connect/auth?")
        append(
            listOf(
                "client_id" to clientId,
                "response_type" to "code",
                "scope" to SCOPE,
                "redirect_uri" to redirectUri,
                "state" to state,
                "code_challenge" to codeChallenge,
                "code_challenge_method" to "S256",
            ).joinToString("&") { (name, value) -> "$name=${form(value)}" },
        )
    }

    fun deepLink(callbackUrl: String, refreshToken: String, email: String): String =
        "$callbackUrl?refresh-token=${strict(refreshToken)}&email=${strict(email)}"

    private fun realmRoot(baseUrl: String, realm: String): String =
        "${baseUrl.trimEnd('/')}/realms/$realm"

    private fun form(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

    private fun strict(value: String): String = form(value).replace("+", "%20")
}
