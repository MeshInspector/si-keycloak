package io.smileinspector.keycloak.integration.backend.dto

import com.fasterxml.jackson.annotation.JsonProperty

data class CompleteRegistrationRequest(
    val uid: String? = null,
    val email: String? = null,
    val username: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val appName: String = AppName.SMILEINSPECTOR,
    val accountUid: String? = null,
    val roleUids: List<String> = emptyList(),
    @get:JsonProperty("isConsentAccepted")
    val isConsentAccepted: Boolean = false,
    val marketingEmailsOptIn: Boolean = false,
)

object AppName {
    const val SMILEINSPECTOR = "SMILEINSPECTOR"
    const val MESHINSPECTOR = "MESHINSPECTOR"

    const val LOGIN_THEME_ATTRIBUTE = "login_theme"
    private const val MESHINSPECTOR_LOGIN_THEME = "meshinspector-login"

    fun forLoginTheme(loginTheme: String?): String =
        if (loginTheme == MESHINSPECTOR_LOGIN_THEME) MESHINSPECTOR else SMILEINSPECTOR
}
