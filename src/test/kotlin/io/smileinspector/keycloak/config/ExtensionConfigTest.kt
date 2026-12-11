package io.smileinspector.keycloak.config

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import java.time.Duration
import org.keycloak.Config

class ExtensionConfigTest : StringSpec({

    fun scope(values: Map<String, String?>): Config.Scope = mockk<Config.Scope>().also { scope ->
        every { scope.get(any<String>()) } answers { values[firstArg<String>()] }
    }

    "from reads the auth api base url out of the provider scope" {
        val config = ExtensionConfig.from(scope(mapOf("auth-api-base-url" to "https://api.dev.example.io")))

        config.authApiBaseUrl shouldBe "https://api.dev.example.io"
    }

    "from treats a blank auth api base url as absent" {
        ExtensionConfig.from(scope(mapOf("auth-api-base-url" to "   "))).authApiBaseUrl shouldBe null
    }

    "the auth api timeouts fall back to two and ten seconds" {
        val config = ExtensionConfig.from(scope(emptyMap()))

        config.authConnectTimeout shouldBe Duration.ofSeconds(2)
        config.authRequestTimeout shouldBe Duration.ofSeconds(10)
    }

    "the auth api timeouts are configurable in milliseconds" {
        val config = ExtensionConfig.from(
            scope(
                mapOf(
                    "auth-api-connect-timeout-ms" to "500",
                    "auth-api-request-timeout-ms" to "15000",
                ),
            ),
        )

        config.authConnectTimeout shouldBe Duration.ofMillis(500)
        config.authRequestTimeout shouldBe Duration.ofMillis(15_000)
    }

    "requireAuthApiBaseUrl fails loudly and names the variable to set" {
        val thrown = shouldThrow<IllegalArgumentException> {
            ExtensionConfig.from(scope(emptyMap())).requireAuthApiBaseUrl()
        }

        thrown.message.shouldNotBeNull() shouldContain ExtensionConfig.ENV_AUTH_API_BASE_URL
    }

    "a config built without the auth api parameters still compiles and defaults them" {
        val config = ExtensionConfig(
            umsBaseUrl = "https://ums",
            umsApiToken = "t",
            umsServiceClientId = null,
            umsServiceClientSecret = null,
            connectTimeout = Duration.ofSeconds(1),
            requestTimeout = Duration.ofSeconds(1),
        )

        config.authApiBaseUrl shouldBe null
        config.authConnectTimeout shouldBe Duration.ofSeconds(2)
    }

    "the desktop callback schemes fall back to the three desktop apps" {
        ExtensionConfig.from(scope(emptyMap())).desktopCallbackSchemes shouldBe listOf(
            "smileinspector://",
            "smileviewer://",
            "meshinspector://",
        )
    }

    "the desktop callback schemes are configurable as a space separated list" {
        val config = ExtensionConfig.from(
            scope(mapOf("desktop-callback-schemes" to "smileinspector://  example://")),
        )

        config.desktopCallbackSchemes shouldBe listOf("smileinspector://", "example://")
    }

    "the keycloak base url is absent unless configured" {
        ExtensionConfig.from(scope(emptyMap())).keycloakBaseUrl shouldBe null
        ExtensionConfig.from(scope(mapOf("keycloak-base-url" to "https://id.dev.example.io")))
            .keycloakBaseUrl shouldBe "https://id.dev.example.io"
    }

    "the web app url is read from the provider scope and absent by default" {
        ExtensionConfig.from(scope(emptyMap())).webAppUrl shouldBe null
        ExtensionConfig.from(scope(mapOf("web-app-url" to "https://app.dev.example.com")))
            .webAppUrl shouldBe "https://app.dev.example.com"
    }
})
