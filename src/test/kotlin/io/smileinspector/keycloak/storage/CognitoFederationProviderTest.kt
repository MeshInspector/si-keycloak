package io.smileinspector.keycloak.storage

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.smileinspector.keycloak.integration.auth.AuthApiClient
import io.smileinspector.keycloak.integration.auth.dto.AuthLoginRequest
import io.smileinspector.keycloak.integration.auth.dto.AuthLoginResponse
import io.smileinspector.keycloak.integration.backend.BackendApiProvider
import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import io.smileinspector.keycloak.integration.backend.dto.LookupByEmailResponse
import io.smileinspector.keycloak.user.UserAttributes
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.keycloak.component.ComponentModel
import org.keycloak.credential.CredentialInput
import org.keycloak.models.KeycloakSession
import org.keycloak.models.RealmModel
import org.keycloak.models.SubjectCredentialManager
import org.keycloak.models.UserCredentialModel
import org.keycloak.models.UserModel
import org.keycloak.models.UserProvider
import org.keycloak.models.credential.PasswordCredentialModel

private const val COMPONENT_ID = "component-1"
private const val UID = "11111111-1111-1111-1111-111111111111"
private const val EMAIL = "migrating@example.com"

class CognitoFederationProviderTest : StringSpec({

    val clock = Clock.fixed(Instant.parse("2026-09-01T10:15:30.500Z"), ZoneOffset.UTC)

    class Fixture {
        val realm = mockk<RealmModel>(relaxed = true)
        val ums = mockk<BackendApiProvider>()
        val authApiClient = mockk<AuthApiClient>()
        val local = mockk<UserProvider>()
        val session = mockk<KeycloakSession>()
        val model = mockk<ComponentModel>()

        init {
            every { session.getProvider(BackendApiProvider::class.java) } returns ums
            every { model.id } returns COMPONENT_ID
        }

        fun provider(clockToUse: Clock) = CognitoFederationProvider(
            session = session,
            model = model,
            authApiClient = authApiClient,
            clock = clockToUse,
            localStorage = { local },
        )

        fun importedUser(): UserModel = mockk<UserModel>(relaxed = true).also { user ->
            every { user.id } returns UID
            every { user.email } returns EMAIL
        }
    }

    fun passwordInput(plaintext: String): CredentialInput = mockk<CredentialInput>().also {
        every { it.type } returns PasswordCredentialModel.TYPE
        every { it.challengeResponse } returns plaintext
    }

    "removeUser succeeds, because after the import the local record is the only copy this owns" {
        val f = Fixture()

        f.provider(clock).removeUser(f.realm, f.importedUser()) shouldBe true
    }

    "addUser declines, so registration creates a local user instead of reaching for Cognito" {
        val f = Fixture()

        f.provider(clock).addUser(f.realm, EMAIL) shouldBe null

        verify(exactly = 0) { f.local.addUser(any(), any(), any(), any(), any()) }
    }

    "getUserByEmail returns null and imports nothing when the ums api does not know the address" {
        val f = Fixture()
        every { f.ums.lookupByEmail(EMAIL) } returns null

        f.provider(clock).getUserByEmail(f.realm, EMAIL) shouldBe null

        verify(exactly = 0) { f.local.addUser(any(), any(), any(), any(), any()) }
    }

    "getUserByEmail imports the user with the uid from the ums api as the keycloak id" {
        val f = Fixture()
        val id = slot<String>()
        val username = slot<String>()
        val imported = f.importedUser()
        every { f.ums.lookupByEmail(EMAIL) } returns LookupByEmailResponse(
            uid = UID,
            email = EMAIL,
            firstName = "Mig",
            lastName = "Rating",
            disabled = false,
        )
        every { f.local.getUserById(f.realm, UID) } returns null
        every { f.local.addUser(f.realm, capture(id), capture(username), true, false) } returns imported

        f.provider(clock).getUserByEmail(f.realm, EMAIL) shouldBe imported

        id.captured shouldBe UID
        username.captured shouldBe EMAIL
        verify {
            imported.email = EMAIL
            imported.firstName = "Mig"
            imported.lastName = "Rating"
            imported.isEmailVerified = true
            imported.federationLink = COMPONENT_ID
            imported.setSingleAttribute(UserAttributes.COGNITO_SUB, UID)
        }
    }

    "an import writes no credential of its own" {
        val f = Fixture()
        val imported = f.importedUser()
        every { f.ums.lookupByEmail(EMAIL) } returns LookupByEmailResponse(uid = UID, email = EMAIL)
        every { f.local.getUserById(f.realm, UID) } returns null
        every { f.local.addUser(f.realm, UID, EMAIL, true, false) } returns imported

        f.provider(clock).getUserByEmail(f.realm, EMAIL)

        verify(exactly = 0) { imported.credentialManager() }
    }

    "a user the ums api reports as disabled is imported disabled" {
        val f = Fixture()
        val imported = f.importedUser()
        every { f.ums.lookupByEmail(EMAIL) } returns LookupByEmailResponse(
            uid = UID,
            email = EMAIL,
            disabled = true,
        )
        every { f.local.getUserById(f.realm, UID) } returns null
        every { f.local.addUser(f.realm, UID, EMAIL, true, false) } returns imported

        f.provider(clock).getUserByEmail(f.realm, EMAIL)

        verify { imported.isEnabled = false }
        verify(exactly = 0) { imported.isEnabled = true }
    }

    "an enabled user is imported enabled, because addUser leaves a fresh user disabled" {
        val f = Fixture()
        val imported = f.importedUser()
        every { f.ums.lookupByEmail(EMAIL) } returns LookupByEmailResponse(uid = UID, email = EMAIL)
        every { f.local.getUserById(f.realm, UID) } returns null
        every { f.local.addUser(f.realm, UID, EMAIL, true, false) } returns imported

        f.provider(clock).getUserByEmail(f.realm, EMAIL)

        verify { imported.isEnabled = true }
        verify(exactly = 0) { imported.isEnabled = false }
    }

    "a second lookup of an already imported user does not add it twice" {
        val f = Fixture()
        val existing = f.importedUser()
        every { f.ums.lookupByEmail(EMAIL) } returns LookupByEmailResponse(uid = UID, email = EMAIL)
        every { f.local.getUserById(f.realm, UID) } returns existing

        f.provider(clock).getUserByEmail(f.realm, EMAIL) shouldBe existing

        verify(exactly = 0) { f.local.addUser(any(), any(), any(), any(), any()) }
    }

    "a ums api lookup failure propagates, so a blip cannot look like a deleted account" {
        val f = Fixture()
        every { f.ums.lookupByEmail(EMAIL) } throws BackendClientException("gateway", statusCode = 502)

        shouldThrow<BackendClientException> { f.provider(clock).getUserByEmail(f.realm, EMAIL) }
    }

    "a response with no uid is refused rather than imported under a generated id" {
        val f = Fixture()
        every { f.ums.lookupByEmail(EMAIL) } returns LookupByEmailResponse(uid = null, email = EMAIL)

        f.provider(clock).getUserByEmail(f.realm, EMAIL) shouldBe null

        verify(exactly = 0) { f.local.addUser(any(), any(), any(), any(), any()) }
    }

    "getUserByUsername looks the address up, because email is the username in this realm" {
        val f = Fixture()
        every { f.ums.lookupByEmail(EMAIL) } returns null

        f.provider(clock).getUserByUsername(f.realm, EMAIL) shouldBe null

        verify { f.ums.lookupByEmail(EMAIL) }
    }

    "getUserById never descends into the ums api, because imported users are local" {
        val f = Fixture()

        f.provider(clock).getUserById(f.realm, UID) shouldBe null

        verify(exactly = 0) { f.ums.lookupByEmail(any()) }
    }

    "the provider supports the password credential type and nothing else" {
        val f = Fixture()
        val provider = f.provider(clock)

        provider.supportsCredentialType(PasswordCredentialModel.TYPE) shouldBe true
        provider.supportsCredentialType("otp") shouldBe false
        provider.isConfiguredFor(f.realm, f.importedUser(), PasswordCredentialModel.TYPE) shouldBe true
        provider.isConfiguredFor(f.realm, f.importedUser(), "otp") shouldBe false
    }

    "isValid accepts the password, stores it locally and takes the user out of federation" {
        val f = Fixture()
        val user = f.importedUser()
        val credentials = mockk<SubjectCredentialManager>()
        val stored = slot<UserCredentialModel>()
        every { user.credentialManager() } returns credentials
        every { credentials.updateCredential(capture(stored)) } returns true
        every { f.authApiClient.login(any()) } returns AuthLoginResponse(accessToken = "at")

        f.provider(clock).isValid(f.realm, user, passwordInput("sup3rS3cret!")) shouldBe true

        stored.captured.type shouldBe PasswordCredentialModel.TYPE
        stored.captured.value shouldBe "sup3rS3cret!"
        verify {
            f.authApiClient.login(AuthLoginRequest(login = EMAIL, password = "sup3rS3cret!"))
            user.setSingleAttribute(UserAttributes.MIGRATED_FROM_COGNITO_AT, "2026-09-01T10:15:30Z")
            user.federationLink = null
        }
    }

    "isValid rejects a 401 without writing anything" {
        val f = Fixture()
        val user = f.importedUser()
        every { f.authApiClient.login(any()) } throws BackendClientException("no", statusCode = 401)

        f.provider(clock).isValid(f.realm, user, passwordInput("wrong")) shouldBe false

        verify(exactly = 0) { user.credentialManager() }
        verify(exactly = 0) { user.federationLink = null }
    }

    "isValid treats an upstream failure as a failed validation rather than letting the user in" {
        val f = Fixture()
        val user = f.importedUser()
        every { f.authApiClient.login(any()) } throws BackendClientException("gateway", statusCode = 502)

        f.provider(clock).isValid(f.realm, user, passwordInput("sup3rS3cret!")) shouldBe false

        verify(exactly = 0) { user.credentialManager() }
    }

    "a credential write that fails still lets the user in, and leaves the federation link in place" {
        val f = Fixture()
        val user = f.importedUser()
        val credentials = mockk<SubjectCredentialManager>()
        every { user.credentialManager() } returns credentials
        every { credentials.updateCredential(any()) } throws RuntimeException("read-only transaction")
        every { f.authApiClient.login(any()) } returns AuthLoginResponse(accessToken = "at")

        f.provider(clock).isValid(f.realm, user, passwordInput("sup3rS3cret!")) shouldBe true

        verify(exactly = 0) { user.federationLink = null }
    }

    "isValid ignores a credential type it does not handle and never calls the auth api" {
        val f = Fixture()
        val input = mockk<CredentialInput>()
        every { input.type } returns "otp"

        f.provider(clock).isValid(f.realm, f.importedUser(), input) shouldBe false

        verify(exactly = 0) { f.authApiClient.login(any()) }
    }

    "isValid refuses a user with no email rather than posting a null login" {
        val f = Fixture()
        val user = mockk<UserModel>(relaxed = true)
        every { user.id } returns UID
        every { user.email } returns null

        f.provider(clock).isValid(f.realm, user, passwordInput("sup3rS3cret!")) shouldBe false

        verify(exactly = 0) { f.authApiClient.login(any()) }
    }

    "isValid refuses an empty challenge response rather than posting it" {
        val f = Fixture()
        val input = mockk<CredentialInput>()
        every { input.type } returns PasswordCredentialModel.TYPE
        every { input.challengeResponse } returns ""

        f.provider(clock).isValid(f.realm, f.importedUser(), input) shouldBe false

        verify(exactly = 0) { f.authApiClient.login(any()) }
    }

    "close does not fail" {
        val f = Fixture()
        f.provider(clock).close()
    }
})
