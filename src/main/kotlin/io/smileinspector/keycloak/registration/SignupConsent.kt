package io.smileinspector.keycloak.registration

import io.smileinspector.keycloak.integration.backend.dto.AppName
import jakarta.ws.rs.core.MultivaluedMap
import org.keycloak.models.KeycloakSession
import org.keycloak.sessions.AuthenticationSessionModel

data class SignupConsent(
    val termsAccepted: Boolean,
    val marketingOptIn: Boolean,
) {
    companion object {
        const val TERMS_FIELD = "siTermsAccepted"
        const val MARKETING_FIELD = "siMarketingOptIn"
        const val COOKIE = "si_signup_consent"
        const val TERMS_REQUIRED_MESSAGE = "siTermsRequired"

        private const val TERMS_FLAG = "terms"
        private const val MARKETING_FLAG = "marketing"

        val NONE = SignupConsent(termsAccepted = false, marketingOptIn = false)

        fun required(authSession: AuthenticationSessionModel): Boolean =
            AppName.forLoginTheme(authSession.client?.getAttribute(AppName.LOGIN_THEME_ATTRIBUTE)) == AppName.SMILEINSPECTOR

        fun fromForm(formData: MultivaluedMap<String, String>): SignupConsent =
            SignupConsent(
                termsAccepted = isChecked(formData.getFirst(TERMS_FIELD)),
                marketingOptIn = isChecked(formData.getFirst(MARKETING_FIELD)),
            )

        fun fromCookie(session: KeycloakSession): SignupConsent {
            val flags = session.context.requestHeaders?.cookies?.get(COOKIE)?.value
                ?.split('.')
                ?.toSet()
                ?: return NONE
            return SignupConsent(
                termsAccepted = TERMS_FLAG in flags,
                marketingOptIn = TERMS_FLAG in flags && MARKETING_FLAG in flags,
            )
        }

        private fun isChecked(value: String?): Boolean = value == "on" || value == "true"
    }
}
