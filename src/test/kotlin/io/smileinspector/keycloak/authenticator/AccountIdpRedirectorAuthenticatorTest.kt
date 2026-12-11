package io.smileinspector.keycloak.authenticator

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.smileinspector.keycloak.idp.ExternalIdp
import jakarta.ws.rs.core.Response
import org.keycloak.authentication.AuthenticationFlowContext
import org.keycloak.authentication.AuthenticationFlowError
import org.keycloak.forms.login.LoginFormsProvider
import org.keycloak.models.ClientModel
import org.keycloak.models.IdentityProviderModel
import org.keycloak.models.IdentityProviderStorageProvider
import org.keycloak.models.KeycloakSession
import org.keycloak.models.utils.FormMessage
import org.keycloak.sessions.AuthenticationSessionModel

private class RedirectorFixture(
    clientIdpAlias: String?,
    idp: IdentityProviderModel? = null,
    forwardedError: FormMessage? = null,
) {
    val client = mockk<ClientModel> {
        every { clientId } returns "embed-acc"
        every { getAttribute(ExternalIdp.CLIENT_ATTRIBUTE) } returns clientIdpAlias
    }
    val identityProviders = mockk<IdentityProviderStorageProvider> {
        every { getByAlias(any()) } returns idp
    }
    val session = mockk<KeycloakSession> {
        every { identityProviders() } returns this@RedirectorFixture.identityProviders
    }
    val authSession = mockk<AuthenticationSessionModel> {
        every { this@mockk.client } returns this@RedirectorFixture.client
    }
    val errorMessage = slot<String>()
    val status = slot<Response.Status>()
    val forms = mockk<LoginFormsProvider> {
        every { setError(capture(errorMessage), *anyVararg()) } returns this
        every { createErrorPage(capture(status)) } returns mockk()
    }
    var failedWith: AuthenticationFlowError? = null
    val context = mockk<AuthenticationFlowContext> {
        every { authenticationSession } returns authSession
        every { this@mockk.session } returns this@RedirectorFixture.session
        every { forwardedErrorMessage } returns forwardedError
        every { form() } returns forms
        every { failure(any(), any()) } answers { failedWith = firstArg() }
    }

    fun authenticate() = AccountIdpRedirectorAuthenticator().authenticate(context)
}

private fun idp(alias: String, enabled: Boolean) = IdentityProviderModel().also {
    it.alias = alias
    it.isEnabled = enabled
}

class AccountIdpRedirectorAuthenticatorTest : StringSpec({

    "a client with no identity provider attribute gets an error page, not our login form" {
        val f = RedirectorFixture(clientIdpAlias = null)

        f.authenticate()

        f.failedWith shouldBe AuthenticationFlowError.IDENTITY_PROVIDER_NOT_FOUND
        f.errorMessage.captured shouldBe "siEmbedIdpUnavailable"
        f.status.captured shouldBe Response.Status.INTERNAL_SERVER_ERROR
    }

    "a client pointing at a missing identity provider fails" {
        val f = RedirectorFixture(clientIdpAlias = "idp-gone")

        f.authenticate()

        f.failedWith shouldBe AuthenticationFlowError.IDENTITY_PROVIDER_DISABLED
        f.errorMessage.captured shouldBe "siEmbedIdpUnavailable"
    }

    "a client pointing at a disabled identity provider fails" {
        val f = RedirectorFixture(clientIdpAlias = "idp-acc", idp = idp("idp-acc", enabled = false))

        f.authenticate()

        f.failedWith shouldBe AuthenticationFlowError.IDENTITY_PROVIDER_DISABLED
    }

    "an error the identity provider sent back is shown instead of redirecting into it again" {
        val f = RedirectorFixture(
            clientIdpAlias = "idp-acc",
            idp = idp("idp-acc", enabled = true),
            forwardedError = FormMessage(null, "identityProviderUnexpectedErrorMessage"),
        )

        f.authenticate()

        f.failedWith shouldBe AuthenticationFlowError.IDENTITY_PROVIDER_ERROR
        f.errorMessage.captured shouldBe "identityProviderUnexpectedErrorMessage"
        f.status.captured shouldBe Response.Status.BAD_GATEWAY
    }
})
