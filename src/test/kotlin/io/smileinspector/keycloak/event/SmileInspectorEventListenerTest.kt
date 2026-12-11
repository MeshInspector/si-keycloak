package io.smileinspector.keycloak.event

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.maps.shouldContainExactly
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.smileinspector.keycloak.integration.backend.BackendApiProvider
import io.smileinspector.keycloak.user.UserAttributes
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.keycloak.events.Event
import org.keycloak.events.EventType
import org.keycloak.models.KeycloakSession
import org.keycloak.models.RealmModel
import org.keycloak.models.RealmProvider
import org.keycloak.models.UserModel
import org.keycloak.models.UserProvider

private const val REALM_ID = "smileinspector"

private const val USER_ID = "0d0d5a3c-1a2b-4c5d-8e9f-000000000001"

private const val EMAIL = "new@example.com"

private val FIXED_CLOCK: Clock = Clock.fixed(Instant.parse("2026-08-28T10:15:30.987Z"), ZoneOffset.UTC)

private const val NOW = "2026-08-28T10:15:30Z"

private class Fixture(
    existing: Map<String, String> = emptyMap(),
    userFound: Boolean = true,
) {
    val attributes = existing.toMutableMap()
    val provider = mockk<BackendApiProvider>()
    val user = mockk<UserModel>()
    val session = mockk<KeycloakSession>()

    init {
        val realm = mockk<RealmModel>()
        every { session.realms() } returns mockk<RealmProvider> { every { getRealm(REALM_ID) } returns realm }
        every { session.users() } returns mockk<UserProvider> {
            every { getUserById(realm, USER_ID) } returns if (userFound) user else null
        }
        every { session.getProvider(BackendApiProvider::class.java) } returns provider
        every { user.email } returns EMAIL
        every { user.getFirstAttribute(any()) } answers { attributes[firstArg()] }
        every { user.setSingleAttribute(any(), any()) } answers { attributes[firstArg()] = secondArg() }
    }

    fun onEvent(type: EventType, clientId: String? = null, details: Map<String, String>? = null) =
        SmileInspectorEventListener(session, FIXED_CLOCK).onEvent(
            Event().apply {
                this.type = type
                this.realmId = REALM_ID
                this.userId = USER_ID
                clientId?.let { this.clientId = it }
                details?.let { this.details = it }
            },
        )
}

class SmileInspectorEventListenerTest : StringSpec({

    "a first login stamps both firstLoginAt and lastLoginAt" {
        val fixture = Fixture()

        fixture.onEvent(EventType.LOGIN)

        fixture.attributes shouldContainExactly mapOf(
            UserAttributes.FIRST_LOGIN_AT to NOW,
            UserAttributes.LAST_LOGIN_AT to NOW,
        )
    }

    "a later login moves lastLoginAt forward and does not touch firstLoginAt" {
        val fixture = Fixture(
            existing = mapOf(
                UserAttributes.FIRST_LOGIN_AT to "2025-06-01T09:00:00Z",
                UserAttributes.LAST_LOGIN_AT to "2026-01-01T00:00:00Z",
            ),
        )

        fixture.onEvent(EventType.LOGIN)

        fixture.attributes shouldContainExactly mapOf(
            UserAttributes.FIRST_LOGIN_AT to "2025-06-01T09:00:00Z",
            UserAttributes.LAST_LOGIN_AT to NOW,
        )
    }

    "a user that already has a last login but no first login is not given a fabricated one" {
        val fixture = Fixture(existing = mapOf(UserAttributes.LAST_LOGIN_AT to "2026-01-01T00:00:00Z"))

        fixture.onEvent(EventType.LOGIN)

        fixture.attributes shouldNotContainKey UserAttributes.FIRST_LOGIN_AT
    }

    "the login records which client was used" {
        val fixture = Fixture()

        fixture.onEvent(EventType.LOGIN, clientId = "portal-smileinspector")

        fixture.attributes[UserAttributes.LAST_LOGIN_CLIENT_ID] shouldBe "portal-smileinspector"
    }

    "a login with no client id leaves the previous one alone" {
        val fixture = Fixture(existing = mapOf(UserAttributes.LAST_LOGIN_CLIENT_ID to "user-management"))

        fixture.onEvent(EventType.LOGIN)

        fixture.attributes[UserAttributes.LAST_LOGIN_CLIENT_ID] shouldBe "user-management"
    }

    "events other than LOGIN and REGISTER leave the user untouched" {
        val fixture = Fixture()

        fixture.onEvent(EventType.LOGOUT)

        verify(exactly = 0) { fixture.user.setSingleAttribute(any(), any()) }
    }

    "a login for a user that no longer exists is swallowed" {
        val fixture = Fixture(userFound = false)

        fixture.onEvent(EventType.LOGIN)

        fixture.attributes shouldContainExactly emptyMap()
    }

    "a registration UMS knows about is marked as linked" {
        val fixture = Fixture()
        every { fixture.provider.emailExists(EMAIL) } returns true

        fixture.onEvent(EventType.REGISTER, details = mapOf("email" to EMAIL))

        fixture.attributes[UserAttributes.UMS_LINKED] shouldBe "true"
    }

    "a registration that bypassed UMS is marked, so the account is findable rather than only logged" {
        val fixture = Fixture()
        every { fixture.provider.emailExists(EMAIL) } returns false

        fixture.onEvent(EventType.REGISTER, details = mapOf("email" to EMAIL))

        fixture.attributes[UserAttributes.UMS_LINKED] shouldBe "false"
    }

    "a registration event with no email falls back to the user's own address" {
        val fixture = Fixture()
        every { fixture.provider.emailExists(EMAIL) } returns true

        fixture.onEvent(EventType.REGISTER)

        fixture.attributes[UserAttributes.UMS_LINKED] shouldBe "true"
    }
})
