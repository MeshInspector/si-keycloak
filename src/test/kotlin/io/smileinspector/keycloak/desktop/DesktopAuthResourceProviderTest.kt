package io.smileinspector.keycloak.desktop

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.smileinspector.keycloak.config.ExtensionConfig
import jakarta.ws.rs.core.Response
import java.net.URI
import java.time.Duration
import org.keycloak.forms.login.LoginFormsProvider
import org.keycloak.models.KeycloakContext
import org.keycloak.models.KeycloakSession
import org.keycloak.models.KeycloakUriInfo
import org.keycloak.models.RealmModel
import org.keycloak.models.SingleUseObjectProvider

class DesktopAuthResourceProviderTest : StringSpec({

    fun config() = ExtensionConfig(
        umsBaseUrl = null,
        umsApiToken = null,
        umsServiceClientId = null,
        umsServiceClientSecret = null,
        connectTimeout = Duration.ofSeconds(2),
        requestTimeout = Duration.ofSeconds(5),
        keycloakBaseUrl = "https://id.dev.example.com",
    )

    fun forms(attributes: MutableMap<String, Any?> = mutableMapOf()): LoginFormsProvider {
        val provider = mockk<LoginFormsProvider>(relaxed = true)
        every { provider.setAttribute(any(), any()) } answers {
            attributes[firstArg()] = secondArg()
            provider
        }
        every { provider.createForm(any()) } returns Response.ok("page").build()
        return provider
    }

    fun session(store: SingleUseObjectProvider, provider: LoginFormsProvider): KeycloakSession {
        val realm = mockk<RealmModel>().also { every { it.name } returns "main" }
        val uriInfo = mockk<KeycloakUriInfo>().also {
            every { it.baseUri } returns URI.create("https://id.dev.example.com/")
        }
        val context = mockk<KeycloakContext>().also {
            every { it.realm } returns realm
            every { it.uri } returns uriInfo
        }
        return mockk<KeycloakSession>().also {
            every { it.context } returns context
            every { it.singleUseObjects() } returns store
            every { it.getProvider(LoginFormsProvider::class.java) } returns provider
        }
    }

    "sign-in redirects to the authorization endpoint and stores the verifier" {
        val store = mockk<SingleUseObjectProvider>(relaxed = true)
        val key = slot<String>()
        val notes = slot<Map<String, String>>()
        every { store.put(capture(key), any(), capture(notes)) } returns Unit

        val response = DesktopAuthResourceProvider(session(store, forms()), config())
            .signIn("smileinspector:///", "desktop-application", "Windows", "1.0.0")

        response.status shouldBe Response.Status.FOUND.statusCode

        val location = response.location.toString()
        location shouldContain "/realms/main/protocol/openid-connect/auth?"
        location shouldContain "client_id=smileinspector"
        location shouldContain "code_challenge_method=S256"
        location shouldContain "scope=openid+profile+email+offline_access"

        key.captured shouldContain "desktop-auth."
        notes.captured["callbackUrl"] shouldBe "smileinspector:///"
        val verifier = notes.captured.getValue("verifier")
        location shouldContain "code_challenge=${DesktopPkce.challengeFor(verifier)}"
    }

    "sign-in rejects a callback url outside the allowlist" {
        val store = mockk<SingleUseObjectProvider>(relaxed = true)

        val response = DesktopAuthResourceProvider(session(store, forms()), config())
            .signIn("evil://steal", null, null, null)

        response.status shouldBe Response.Status.BAD_REQUEST.statusCode
        verify(exactly = 0) { store.put(any(), any(), any()) }
    }

    "the callback rejects an unknown state" {
        val store = mockk<SingleUseObjectProvider>(relaxed = true)
        every { store.remove(any()) } returns null

        val response = DesktopAuthResourceProvider(session(store, forms()), config())
            .callback("the-code", "unknown-state", null, null)

        response.status shouldBe Response.Status.BAD_REQUEST.statusCode
    }

    "the callback surfaces an authorization error without a deep link" {
        val store = mockk<SingleUseObjectProvider>(relaxed = true)
        every { store.remove(any()) } returns mapOf(
            "callbackUrl" to "smileinspector:///",
            "verifier" to "v",
        )
        val attributes = mutableMapOf<String, Any?>()

        val response = DesktopAuthResourceProvider(session(store, forms(attributes)), config())
            .callback(null, "st4te", "access_denied", "the user said no")

        response.status shouldBe Response.Status.BAD_REQUEST.statusCode
        attributes["desktopError"].toString() shouldContain "access_denied"
        attributes.containsKey("deepLink") shouldBe false
    }

    "responses are not cached and leak no referrer" {
        val store = mockk<SingleUseObjectProvider>(relaxed = true)

        val response = DesktopAuthResourceProvider(session(store, forms()), config())
            .signIn("smileinspector:///", null, null, null)

        response.getHeaderString("Cache-Control") shouldBe "no-store"
        response.getHeaderString("Referrer-Policy") shouldBe "no-referrer"
    }

    "the provider exposes itself as the jax-rs resource" {
        val store = mockk<SingleUseObjectProvider>(relaxed = true)
        val provider = DesktopAuthResourceProvider(session(store, forms()), config())

        provider.resource shouldNotBe null
    }

    "both branches of the launch page carry the logout url, and the web app url when configured" {
        val store = mockk<SingleUseObjectProvider>(relaxed = true)
        every { store.remove(any()) } returns null
        val attributes = mutableMapOf<String, Any?>()

        DesktopAuthResourceProvider(
            session(store, forms(attributes)),
            config().copy(webAppUrl = "https://app.dev.example.com"),
        ).callback("the-code", "unknown-state", null, null)

        attributes["logoutUrl"] shouldBe
            "https://id.dev.example.com/realms/main/protocol/openid-connect/logout"
        attributes["webAppUrl"] shouldBe "https://app.dev.example.com"
    }

    "the web app url is left unset when it is not configured" {
        val store = mockk<SingleUseObjectProvider>(relaxed = true)
        every { store.remove(any()) } returns null
        val attributes = mutableMapOf<String, Any?>()

        DesktopAuthResourceProvider(session(store, forms(attributes)), config())
            .callback("the-code", "unknown-state", null, null)

        attributes.containsKey("webAppUrl") shouldBe false
        attributes.containsKey("logoutUrl") shouldBe true
    }
})
