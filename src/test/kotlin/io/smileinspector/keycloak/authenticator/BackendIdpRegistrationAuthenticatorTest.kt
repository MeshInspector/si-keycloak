package io.smileinspector.keycloak.authenticator

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import io.smileinspector.keycloak.idp.ExternalIdp
import io.smileinspector.keycloak.integration.backend.BackendApiProvider
import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import io.smileinspector.keycloak.integration.backend.dto.AppName
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationRequest
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationResponse
import io.smileinspector.keycloak.integration.backend.dto.InvitationResponse
import io.smileinspector.keycloak.integration.backend.dto.LookupByEmailResponse
import io.smileinspector.keycloak.invitation.INVITED_ACCOUNT_CLIENT_NOTE
import io.smileinspector.keycloak.invitation.LOGIN_HINT_CLIENT_NOTE
import io.smileinspector.keycloak.registration.SignupConsent
import io.smileinspector.keycloak.session.OnboardingType
import io.smileinspector.keycloak.user.UserAttributes
import jakarta.ws.rs.core.Cookie
import jakarta.ws.rs.core.Response
import org.keycloak.authentication.AuthenticationFlowContext
import org.keycloak.authentication.AuthenticationFlowError
import org.keycloak.authentication.authenticators.broker.AbstractIdpAuthenticator
import org.keycloak.forms.login.LoginFormsProvider
import org.keycloak.models.ClientModel
import org.keycloak.models.IdentityProviderModel
import org.keycloak.models.IdentityProviderStorageProvider
import org.keycloak.models.KeycloakSession
import org.keycloak.models.RealmModel
import org.keycloak.models.UserModel
import org.keycloak.models.UserProvider
import org.keycloak.sessions.AuthenticationSessionModel

private const val KC_ID = "kc-user-1"
private const val EMAIL = "new@example.com"

private const val INVITED_ACCOUNT = "acc-1"

// Honours the account filter the real endpoint applies: AMS returns nothing when the account is missing.
private fun pendingInvitationsFor(vararg emails: String): (String, String) -> InvitationResponse? {
    val known = emails.map { it.lowercase() }.toSet()
    return { accountUid, email ->
        if (accountUid == INVITED_ACCOUNT && email.lowercase() in known) {
            InvitationResponse(
                uid = "inv-1",
                accountUid = accountUid,
                email = email,
                status = "PENDING",
                roleUids = listOf("role-1"),
            )
        } else {
            null
        }
    }
}

private class IdpFixture(
    existingUserInfo: String? = null,
    loginTheme: String? = null,
    email: String? = EMAIL,
    hintedEmail: String? = null,
    invitedAccount: String? = INVITED_ACCOUNT,
    pending: (String, String) -> InvitationResponse? = { _, _ -> null },
    brokeringIdp: String? = null,
    idpConfig: Map<String, String> = emptyMap(),
    consentCookie: String? = null,
) {
    val attributes = mutableMapOf<String, String>()
    val provider = mockk<BackendApiProvider>()
    val users = mockk<UserProvider>(relaxed = true)
    val realm = mockk<RealmModel>()
    val identityProviders = mockk<IdentityProviderStorageProvider> {
        every { getByAlias(any()) } returns null
        brokeringIdp?.let { alias ->
            every { getByAlias(alias) } returns IdentityProviderModel().also {
                it.alias = alias
                it.config = idpConfig.toMutableMap()
            }
        }
    }
    val session = mockk<KeycloakSession> {
        every { getProvider(BackendApiProvider::class.java) } returns provider
        every { users() } returns users
        every { identityProviders() } returns this@IdpFixture.identityProviders
        every { context.requestHeaders.cookies } returns
            consentCookie?.let { mapOf(SignupConsent.COOKIE to Cookie(SignupConsent.COOKIE, it)) } ?: emptyMap<String, Cookie>()
    }
    val user = mockk<UserModel>(relaxed = true).also { u ->
        every { u.id } returns KC_ID
        every { u.email } returns email
        every { u.username } returns email
        every { u.firstName } returns "Ada"
        every { u.lastName } returns "Lovelace"
        every { u.setSingleAttribute(any(), any()) } answers {
            this@IdpFixture.attributes[firstArg<String>()] = secondArg<String>()
        }
    }
    val client = mockk<ClientModel> { every { getAttribute("login_theme") } returns loginTheme }
    val authSession = mockk<AuthenticationSessionModel>(relaxed = true) {
        every { this@mockk.client } returns this@IdpFixture.client
        every { getAuthNote(AbstractIdpAuthenticator.EXISTING_USER_INFO) } returns existingUserInfo
        every { getClientNote(LOGIN_HINT_CLIENT_NOTE) } returns hintedEmail
        every { getClientNote(INVITED_ACCOUNT_CLIENT_NOTE) } returns invitedAccount
        every { getAuthNote(AbstractIdpAuthenticator.BROKERED_CONTEXT_NOTE) } returns
            brokeringIdp?.let { "{\"identityProviderId\":\"$it\"}" }
    }
    val errorMessage = slot<String>()
    val forms = mockk<LoginFormsProvider>()
    var failedWith: AuthenticationFlowError? = null
    var succeeded = false
    val context = mockk<AuthenticationFlowContext> {
        every { this@mockk.user } returns this@IdpFixture.user
        every { authenticationSession } returns authSession
        every { this@mockk.realm } returns this@IdpFixture.realm
        every { success() } answers { succeeded = true }
        every { failure(any(), any()) } answers { failedWith = firstArg() }
        every { form() } returns forms
    }

    init {
        every { forms.setError(capture(errorMessage)) } returns forms
        every { forms.setError(capture(errorMessage), *varargAny { true }) } returns forms
        every { forms.createErrorPage(any()) } returns mockk<Response>()
        every { provider.findPendingInvitation(any(), any()) } answers { pending(firstArg(), secondArg()) }
        every { provider.acceptInvitation(any()) } returns Unit
    }

    fun authenticate() = BackendIdpRegistrationAuthenticator(session).authenticate(context)
}

class BackendIdpRegistrationAuthenticatorTest : StringSpec({

    "a brand new google user is registered in UMS under the keycloak id" {
        val f = IdpFixture()
        every { f.provider.lookupByEmail(EMAIL) } returns null
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns
            CompleteRegistrationResponse(uid = KC_ID, accountUid = "acc-1")

        f.authenticate()

        f.succeeded shouldBe true
        request.captured shouldBe CompleteRegistrationRequest(
            uid = KC_ID,
            email = EMAIL,
            username = EMAIL,
            firstName = "Ada",
            lastName = "Lovelace",
            appName = AppName.SMILEINSPECTOR,
        )
        f.attributes[UserAttributes.UMS_USER_UID] shouldBe KC_ID
    }

    "a user UMS already knows is left alone, so linking google to an account creates no duplicate" {
        val f = IdpFixture(existingUserInfo = "some-existing-user")
        every { f.provider.lookupByEmail(EMAIL) } returns LookupByEmailResponse(uid = KC_ID, email = EMAIL)

        f.authenticate()

        f.succeeded shouldBe true
        verify(exactly = 0) { f.provider.completeRegistration(any()) }
        f.attributes[UserAttributes.UMS_USER_UID] shouldBe KC_ID
    }

    "a uid that disagrees with the keycloak id fails the login rather than papering over it" {
        val f = IdpFixture()
        every { f.provider.lookupByEmail(EMAIL) } returns LookupByEmailResponse(uid = "someone-else", email = EMAIL)

        f.authenticate()

        f.succeeded shouldBe false
        f.failedWith shouldBe AuthenticationFlowError.INTERNAL_ERROR
        verify(exactly = 0) { f.provider.completeRegistration(any()) }
    }

    "the meshinspector login theme brands the registration" {
        val f = IdpFixture(loginTheme = "meshinspector-login")
        every { f.provider.lookupByEmail(EMAIL) } returns null
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(uid = KC_ID)

        f.authenticate()

        request.captured.appName shouldBe AppName.MESHINSPECTOR
    }

    "a failed registration removes the keycloak user this flow had just created" {
        val f = IdpFixture(existingUserInfo = null)
        every { f.provider.lookupByEmail(EMAIL) } returns null
        every { f.provider.completeRegistration(any()) } throws BackendClientException("boom", statusCode = 500)

        f.authenticate()

        f.succeeded shouldBe false
        f.errorMessage.captured shouldBe "siRegistrationUnavailable"
        verify(exactly = 1) { f.users.removeUser(f.realm, f.user) }
    }

    "a full account removes the keycloak user and names the limit instead of asking to retry" {
        val f = IdpFixture(existingUserInfo = null)
        every { f.provider.lookupByEmail(EMAIL) } returns null
        every { f.provider.completeRegistration(any()) } throws BackendClientException(
            "limit",
            statusCode = 409,
            errorCode = "LIMIT_EXCEEDED",
            limit = "maxUsersPerAccount",
        )

        f.authenticate()

        f.succeeded shouldBe false
        f.errorMessage.captured shouldBe "siAccountUsersLimitReached"
        verify(exactly = 1) { f.users.removeUser(f.realm, f.user) }
    }

    "a failed registration never removes an account that was only being linked" {
        val f = IdpFixture(existingUserInfo = "some-existing-user")
        every { f.provider.lookupByEmail(EMAIL) } returns null
        every { f.provider.completeRegistration(any()) } throws BackendClientException("boom", statusCode = 500)

        f.authenticate()

        f.succeeded shouldBe false
        verify(exactly = 0) { f.users.removeUser(any(), any()) }
    }

    "an unreachable UMS fails the login without guessing, because the state is unknown" {
        val f = IdpFixture()
        every { f.provider.lookupByEmail(EMAIL) } throws BackendClientException("down", statusCode = 503)

        f.authenticate()

        f.succeeded shouldBe false
        f.errorMessage.captured shouldBe "siRegistrationUnavailable"
        verify(exactly = 0) { f.provider.completeRegistration(any()) }
        verify(exactly = 0) { f.users.removeUser(any(), any()) }
    }

    "a broker that returned no email fails rather than registering a user UMS cannot key" {
        val f = IdpFixture(email = null)

        f.authenticate()

        f.succeeded shouldBe false
        f.attributes.shouldNotContainKey(UserAttributes.UMS_USER_UID)
        verify(exactly = 0) { f.provider.completeRegistration(any()) }
    }
    "an invited google sign-up joins the invited account with the invited roles" {
        val f = IdpFixture(pending = pendingInvitationsFor(EMAIL))
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.lookupByEmail(any()) } returns null
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(
            uid = "ums-user-1",
            accountUid = "acc-1",
        )

        f.authenticate()

        f.succeeded shouldBe true
        request.captured.accountUid shouldBe "acc-1"
        request.captured.roleUids shouldContainExactly listOf("role-1")
        f.attributes[UserAttributes.ONBOARDING_TYPE] shouldBe OnboardingType.INVITATION.name
        f.attributes[UserAttributes.INVITATION_UID] shouldBe "inv-1"
    }

    "the invitation is accepted only once the google user is registered" {
        val f = IdpFixture(pending = pendingInvitationsFor(EMAIL))
        every { f.provider.lookupByEmail(any()) } returns null
        every { f.provider.completeRegistration(any()) } returns CompleteRegistrationResponse(uid = "ums-user-1")

        f.authenticate()

        verifyOrder {
            f.provider.completeRegistration(any())
            f.provider.acceptInvitation("inv-1")
        }
    }

    "a failed registration leaves the invitation unspent" {
        val f = IdpFixture(pending = pendingInvitationsFor(EMAIL))
        every { f.provider.lookupByEmail(any()) } returns null
        every { f.provider.completeRegistration(any()) } throws BackendClientException("boom", statusCode = 500)

        f.authenticate()

        f.failedWith shouldBe AuthenticationFlowError.INTERNAL_ERROR
        verify(exactly = 0) { f.provider.acceptInvitation(any()) }
    }

    "signing in with a google account the invitation was not sent to is refused, not silently self-registered" {
        val f = IdpFixture(hintedEmail = "invited@example.com", pending = pendingInvitationsFor("invited@example.com"))
        every { f.provider.lookupByEmail(any()) } returns null

        f.authenticate()

        f.failedWith shouldBe AuthenticationFlowError.INVALID_USER
        f.errorMessage.captured shouldBe "siInvitationEmailMismatch"
        verify(exactly = 0) { f.provider.completeRegistration(any()) }
        verify(exactly = 0) { f.provider.acceptInvitation(any()) }
        verify(exactly = 1) { f.users.removeUser(f.realm, f.user) }
    }

    "a refused mismatch keeps a pre-existing account this flow only linked" {
        val f = IdpFixture(
            existingUserInfo = "the-linked-account",
            hintedEmail = "invited@example.com",
            pending = pendingInvitationsFor("invited@example.com"),
        )
        every { f.provider.lookupByEmail(any()) } returns null

        f.authenticate()

        f.failedWith shouldBe AuthenticationFlowError.INVALID_USER
        verify(exactly = 0) { f.users.removeUser(any(), any()) }
    }

    "a stale hint whose address has no invitation does not block an ordinary google sign-up" {
        val f = IdpFixture(hintedEmail = "nobody@example.com")
        every { f.provider.lookupByEmail(any()) } returns null
        every { f.provider.completeRegistration(any()) } returns CompleteRegistrationResponse(uid = "ums-user-1")

        f.authenticate()

        f.succeeded shouldBe true
        f.attributes[UserAttributes.ONBOARDING_TYPE] shouldBe OnboardingType.SELF_REGISTRATION.name
    }

    "no account on the auth request is an ordinary sign-up, and costs no call to AMS" {
        val f = IdpFixture(invitedAccount = null, pending = pendingInvitationsFor(EMAIL))
        every { f.provider.lookupByEmail(any()) } returns null
        every { f.provider.completeRegistration(any()) } returns CompleteRegistrationResponse(uid = "ums-user-1")

        f.authenticate()

        f.succeeded shouldBe true
        f.attributes[UserAttributes.ONBOARDING_TYPE] shouldBe OnboardingType.SELF_REGISTRATION.name
        verify(exactly = 0) { f.provider.findPendingInvitation(any(), any()) }
    }

    "an invitation lookup failure refuses rather than registering into an account of their own" {
        val f = IdpFixture()
        every { f.provider.lookupByEmail(any()) } returns null
        every { f.provider.findPendingInvitation(any(), any()) } throws BackendClientException("boom", statusCode = 503)

        f.authenticate()

        f.failedWith shouldBe AuthenticationFlowError.INTERNAL_ERROR
        verify(exactly = 0) { f.provider.completeRegistration(any()) }
    }

    "an invitation that cannot be marked accepted does not fail a login that already succeeded" {
        val f = IdpFixture(pending = pendingInvitationsFor(EMAIL))
        every { f.provider.lookupByEmail(any()) } returns null
        every { f.provider.completeRegistration(any()) } returns CompleteRegistrationResponse(uid = "ums-user-1")
        every { f.provider.acceptInvitation(any()) } throws BackendClientException("boom", statusCode = 500)

        f.authenticate()

        f.succeeded shouldBe true
        f.attributes.containsKey(UserAttributes.INVITATION_UID) shouldBe false
    }

    "a sign-up through an account's identity provider joins that account" {
        val f = IdpFixture(brokeringIdp = "idp-acc", idpConfig = mapOf(ExternalIdp.ACCOUNT_UID_CONFIG to "tenant-1"))
        every { f.provider.lookupByEmail(EMAIL) } returns null
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns
            CompleteRegistrationResponse(uid = KC_ID, accountUid = "tenant-1")

        f.authenticate()

        f.succeeded shouldBe true
        request.captured.accountUid shouldBe "tenant-1"
        f.attributes[UserAttributes.ONBOARDING_TYPE] shouldBe OnboardingType.EXTERNAL_IDP.name
    }

    "an invitation outranks the account of the identity provider" {
        val f = IdpFixture(
            brokeringIdp = "idp-acc",
            idpConfig = mapOf(ExternalIdp.ACCOUNT_UID_CONFIG to "tenant-1"),
            pending = pendingInvitationsFor(EMAIL),
        )
        every { f.provider.lookupByEmail(EMAIL) } returns null
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(uid = KC_ID)

        f.authenticate()

        request.captured.accountUid shouldBe INVITED_ACCOUNT
        f.attributes[UserAttributes.ONBOARDING_TYPE] shouldBe OnboardingType.INVITATION.name
    }

    "an identity provider with no account, like google, is an ordinary sign-up" {
        val f = IdpFixture(brokeringIdp = "google")
        every { f.provider.lookupByEmail(EMAIL) } returns null
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(uid = KC_ID)

        f.authenticate()

        request.captured.accountUid shouldBe null
        f.attributes[UserAttributes.ONBOARDING_TYPE] shouldBe OnboardingType.SELF_REGISTRATION.name
    }

    "a user UMS already knows keeps their account when they first arrive through an account's identity provider" {
        val f = IdpFixture(
            existingUserInfo = "some-existing-user",
            brokeringIdp = "idp-acc",
            idpConfig = mapOf(ExternalIdp.ACCOUNT_UID_CONFIG to "tenant-1"),
        )
        every { f.provider.lookupByEmail(EMAIL) } returns LookupByEmailResponse(uid = KC_ID, email = EMAIL)

        f.authenticate()

        f.succeeded shouldBe true
        verify(exactly = 0) { f.provider.completeRegistration(any()) }
    }

    "a new user who ticked the consent on the register page before choosing the idp gets it recorded in UMS" {
        val f = IdpFixture(consentCookie = "terms.marketing")
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.lookupByEmail(any()) } returns null
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(uid = KC_ID)

        f.authenticate()

        request.captured.isConsentAccepted shouldBe true
        request.captured.marketingEmailsOptIn shouldBe true
    }

    "a new user who came from the login page, with no consent cookie, is registered without consent" {
        val f = IdpFixture()
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.lookupByEmail(any()) } returns null
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(uid = KC_ID)

        f.authenticate()

        request.captured.isConsentAccepted shouldBe false
        request.captured.marketingEmailsOptIn shouldBe false
    }
})
