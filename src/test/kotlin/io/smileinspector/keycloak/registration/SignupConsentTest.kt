package io.smileinspector.keycloak.registration

import com.fasterxml.jackson.databind.ObjectMapper
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationRequest
import jakarta.ws.rs.core.Cookie
import org.keycloak.models.KeycloakSession

private fun sessionWithCookie(value: String?) = mockk<KeycloakSession> {
    every { context.requestHeaders.cookies } returns
        value?.let { mapOf(SignupConsent.COOKIE to Cookie(SignupConsent.COOKIE, it)) } ?: emptyMap<String, Cookie>()
}

class SignupConsentTest : StringSpec({

    "the cookie carries the terms and the marketing opt-in" {
        SignupConsent.fromCookie(sessionWithCookie("terms.marketing")) shouldBe
            SignupConsent(termsAccepted = true, marketingOptIn = true)
        SignupConsent.fromCookie(sessionWithCookie("terms")) shouldBe
            SignupConsent(termsAccepted = true, marketingOptIn = false)
    }

    "no cookie means no consent" {
        SignupConsent.fromCookie(sessionWithCookie(null)) shouldBe SignupConsent.NONE
        SignupConsent.fromCookie(sessionWithCookie("")) shouldBe SignupConsent.NONE
    }

    "a marketing opt-in without the terms is not taken" {
        SignupConsent.fromCookie(sessionWithCookie("marketing")) shouldBe SignupConsent.NONE
    }

    "UMS reads the consent as isConsentAccepted and marketingEmailsOptIn" {
        val json = ObjectMapper().readTree(
            ObjectMapper().writeValueAsString(CompleteRegistrationRequest(isConsentAccepted = true, marketingEmailsOptIn = true)),
        )

        json["isConsentAccepted"].asBoolean() shouldBe true
        json["marketingEmailsOptIn"].asBoolean() shouldBe true
        json.has("consentAccepted") shouldBe false
    }
})
