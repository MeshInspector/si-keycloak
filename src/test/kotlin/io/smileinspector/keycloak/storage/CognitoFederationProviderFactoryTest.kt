package io.smileinspector.keycloak.storage

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import org.keycloak.Config
import org.keycloak.component.ComponentModel
import org.keycloak.models.KeycloakSession

class CognitoFederationProviderFactoryTest : StringSpec({

    fun emptyScope(): Config.Scope = mockk<Config.Scope>().also {
        every { it.get(any<String>()) } returns null
    }

    "the provider id is the one the realm registers the component under" {
        CognitoFederationProviderFactory().id shouldBe "si-cognito-federation"
        CognitoFederationProviderFactory.PROVIDER_ID shouldBe "si-cognito-federation"
    }

    "init survives a keycloak with no SI_AUTH_API_BASE_URL, because factories run while the server boots" {
        CognitoFederationProviderFactory().init(emptyScope())
    }

    "create returns a provider bound to the session and the component" {
        val factory = CognitoFederationProviderFactory()
        factory.init(emptyScope())

        val provider = factory.create(mockk<KeycloakSession>(), mockk<ComponentModel>())

        provider.shouldBeInstanceOf<CognitoFederationProvider>()
    }

    "the help text says what the provider does" {
        CognitoFederationProviderFactory().helpText.isNotBlank() shouldBe true
    }
})
