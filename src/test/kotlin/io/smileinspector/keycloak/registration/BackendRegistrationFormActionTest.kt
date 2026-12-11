package io.smileinspector.keycloak.registration

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldNotContainKey
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import io.mockk.verifyOrder
import io.smileinspector.keycloak.integration.backend.BackendApiProvider
import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import io.smileinspector.keycloak.integration.backend.dto.AppName
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationRequest
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationResponse
import io.smileinspector.keycloak.integration.backend.dto.InvitationResponse
import io.smileinspector.keycloak.invitation.INVITED_ACCOUNT_CLIENT_NOTE
import io.smileinspector.keycloak.invitation.LOGIN_HINT_CLIENT_NOTE
import io.smileinspector.keycloak.session.AuthenticationSessionNotes
import io.smileinspector.keycloak.session.OnboardingType
import io.smileinspector.keycloak.user.UserAttributes
import jakarta.ws.rs.core.MultivaluedHashMap
import jakarta.ws.rs.core.MultivaluedMap
import org.keycloak.forms.login.LoginFormsProvider
import org.keycloak.authentication.AuthenticationFlowException
import org.keycloak.authentication.FormContext
import org.keycloak.authentication.ValidationContext
import org.keycloak.events.Errors
import org.keycloak.http.HttpRequest
import org.keycloak.models.KeycloakSession
import org.keycloak.models.ClientModel
import org.keycloak.models.RealmModel
import org.keycloak.models.UserModel
import org.keycloak.models.UserProvider
import org.keycloak.models.utils.FormMessage
import org.keycloak.services.messages.Messages
import org.keycloak.sessions.AuthenticationSessionModel

private const val INVITED_ACCOUNT = "acc-1"

// Matches addresses case-insensitively and honours the account filter, as the real endpoint does.
private fun pendingInvitationsFor(vararg emails: String): (String, String) -> InvitationResponse? {
    val known = emails.map { it.lowercase() }.toSet()
    return { accountUid, email ->
        if (accountUid == INVITED_ACCOUNT && email.lowercase() in known) {
            InvitationResponse(
                uid = "inv-1",
                accountUid = accountUid,
                email = email,
                status = "PENDING",
                roleUids = listOf("role-1", "role-2"),
            )
        } else {
            null
        }
    }
}

private class ValidateFixture(
    submittedEmail: String?,
    hintedEmail: String? = null,
    invitedAccount: String? = INVITED_ACCOUNT,
    pending: (String, String) -> InvitationResponse? = { _, _ -> null },
    termsAccepted: Boolean = true,
    loginTheme: String? = null,
) {
    val provider = mockk<BackendApiProvider>()
    val session = mockk<KeycloakSession> {
        every { getProvider(BackendApiProvider::class.java) } returns provider
    }
    val context = mockk<ValidationContext>()
    val errors = slot<List<FormMessage>>()
    val errorEvent = slot<String>()

    init {
        val formData = MultivaluedHashMap<String, String>()
        submittedEmail?.let { formData.add(UserModel.EMAIL, it) }
        if (termsAccepted) formData.add(SignupConsent.TERMS_FIELD, "on")

        every { provider.findPendingInvitation(any(), any()) } answers { pending(firstArg(), secondArg()) }
        every { context.httpRequest } returns mockk<HttpRequest> {
            every { decodedFormParameters } returns formData
        }
        every { context.authenticationSession } returns mockk<AuthenticationSessionModel> {
            every { getClientNote(LOGIN_HINT_CLIENT_NOTE) } returns hintedEmail
            every { getClientNote(INVITED_ACCOUNT_CLIENT_NOTE) } returns invitedAccount
            every { client } returns mockk<ClientModel> { every { getAttribute("login_theme") } returns loginTheme }
        }
        every { context.error(capture(errorEvent)) } returns Unit
        every { context.validationError(any(), capture(errors)) } returns Unit
        every { context.success() } returns Unit
    }

    fun validate() = BackendRegistrationFormAction(session).validate(context)

    fun rejectedWith(field: String?, message: String) {
        errors.captured.map { it.field to it.message } shouldContainExactly listOf(field to message)
        verify(exactly = 0) { context.success() }
    }
}

private class SuccessFixture(
    hintedEmail: String? = null,
    invitedAccount: String? = INVITED_ACCOUNT,
    pending: (String, String) -> InvitationResponse? = { _, _ -> null },
    emailVerified: Boolean = true,
    loginTheme: String? = null,
    submitted: Map<String, String> = emptyMap(),
) {
    val notes = mutableMapOf<String, String?>()
    val attributes = mutableMapOf<String, String>()
    val provider = mockk<BackendApiProvider>()
    val users = mockk<UserProvider>(relaxed = true)
    val realm = mockk<RealmModel>()
    val session = mockk<KeycloakSession> {
        every { getProvider(BackendApiProvider::class.java) } returns provider
        every { users() } returns users
    }
    val user = mockk<UserModel> {
        every { id } returns "kc-user-1"
        every { email } returns "new@example.com"
        every { isEmailVerified } returns emailVerified
        every { username } returns "new@example.com"
        every { firstName } returns "Ada"
        every { lastName } returns "Lovelace"
        every { setSingleAttribute(any(), any()) } answers {
            this@SuccessFixture.attributes[firstArg()] = secondArg()
        }
    }
    val client = mockk<ClientModel> {
        every { getAttribute("login_theme") } returns loginTheme
    }
    val authSession = mockk<AuthenticationSessionModel> {
        every { this@mockk.client } returns this@SuccessFixture.client
        every { getClientNote(LOGIN_HINT_CLIENT_NOTE) } returns hintedEmail
        every { getClientNote(INVITED_ACCOUNT_CLIENT_NOTE) } returns invitedAccount
        every { setAuthNote(any(), any()) } answers { notes[firstArg()] = secondArg<String?>() }
    }
    val context = mockk<FormContext> {
        every { this@mockk.user } returns this@SuccessFixture.user
        every { authenticationSession } returns authSession
        every { this@mockk.realm } returns this@SuccessFixture.realm
        every { httpRequest } returns mockk<HttpRequest> {
            every { decodedFormParameters } returns MultivaluedHashMap<String, String>().apply {
                submitted.forEach { (k, v) -> add(k, v) }
            }
        }
    }

    init {
        every { provider.findPendingInvitation(any(), any()) } answers { pending(firstArg(), secondArg()) }
        every { provider.acceptInvitation(any()) } returns Unit
    }

    fun success() = BackendRegistrationFormAction(session).success(context)
}

class BackendRegistrationFormActionTest : StringSpec({

    "validate rejects a missing email" {
        val f = ValidateFixture(submittedEmail = null)

        f.validate()

        f.rejectedWith(UserModel.EMAIL, Messages.INVALID_EMAIL)
        f.errorEvent.captured shouldBe Errors.INVALID_REGISTRATION
        verify(exactly = 0) { f.provider.emailExists(any()) }
    }

    "validate rejects a malformed email without asking the ums api" {
        val f = ValidateFixture(submittedEmail = "not-an-email")

        f.validate()

        f.rejectedWith(UserModel.EMAIL, Messages.INVALID_EMAIL)
        verify(exactly = 0) { f.provider.emailExists(any()) }
    }

    "validate rejects an address the invitation was not sent to, naming both in the message" {
        val f = ValidateFixture(
            submittedEmail = "someone.else@example.com",
            hintedEmail = "invited@example.com",
            pending = pendingInvitationsFor("invited@example.com"),
        )

        f.validate()

        f.rejectedWith(UserModel.EMAIL, "siInvitationEmailMismatch")
        f.errors.captured.single().parameters.toList() shouldContainExactly
            listOf("someone.else@example.com", "invited@example.com")
        verify(exactly = 0) { f.provider.emailExists(any()) }
    }

    "validate lets a stale hint through when the hinted address has no invitation either" {
        val f = ValidateFixture(
            submittedEmail = "someone.else@example.com",
            hintedEmail = "nobody@example.com",
            pending = pendingInvitationsFor(),
        )
        every { f.provider.emailExists(any()) } returns false

        f.validate()

        verify(exactly = 1) { f.context.success() }
    }

    "validate compares the hinted address case-insensitively" {
        val f = ValidateFixture(
            submittedEmail = "Invited@Example.com",
            hintedEmail = "invited@example.com",
            pending = pendingInvitationsFor("invited@example.com"),
        )
        every { f.provider.emailExists(any()) } returns false

        f.validate()

        verify(exactly = 1) { f.context.success() }
    }

    "validate trims the submitted address before using it" {
        val f = ValidateFixture(submittedEmail = "  new@example.com  ")
        val checked = slot<String>()
        every { f.provider.emailExists(capture(checked)) } returns false

        f.validate()

        checked.captured shouldBe "new@example.com"
        verify(exactly = 1) { f.context.success() }
    }

    "no account on the auth request skips the invitation lookup entirely" {
        val f = ValidateFixture(submittedEmail = "new@example.com", invitedAccount = null)
        every { f.provider.emailExists(any()) } returns false

        f.validate()

        verify(exactly = 1) { f.context.success() }
        verify(exactly = 0) { f.provider.findPendingInvitation(any(), any()) }
    }

    "an account nobody invited this address to yields no invitation, not access to it" {
        val f = ValidateFixture(
            submittedEmail = "new@example.com",
            invitedAccount = "someone-elses-account",
            pending = pendingInvitationsFor("new@example.com"),
        )
        every { f.provider.emailExists(any()) } returns false

        f.validate()

        verify(exactly = 1) { f.context.success() }
    }

    "validate rejects an address UMS already knows, which is the case Keycloak cannot see" {
        val f = ValidateFixture(submittedEmail = "migrated@example.com")
        every { f.provider.emailExists(any()) } returns true

        f.validate()

        f.rejectedWith(UserModel.EMAIL, Messages.EMAIL_EXISTS)
        f.errorEvent.captured shouldBe Errors.EMAIL_IN_USE
    }

    "validate refuses to register rather than guessing when the ums api is unreachable" {
        val f = ValidateFixture(submittedEmail = "new@example.com")
        every { f.provider.emailExists(any()) } throws BackendClientException("boom", statusCode = 503)

        f.validate()

        f.rejectedWith(FormMessage.GLOBAL, "siRegistrationUnavailable")
    }

    "validate refuses rather than guessing when the invitation lookup itself fails" {
        val f = ValidateFixture(submittedEmail = "new@example.com")
        every { f.provider.findPendingInvitation(any(), any()) } throws BackendClientException("boom", statusCode = 503)

        f.validate()

        f.rejectedWith(FormMessage.GLOBAL, "siRegistrationUnavailable")
        verify(exactly = 0) { f.provider.emailExists(any()) }
    }

    "success posts the Keycloak user to UMS and parks the result on the session" {
        val f = SuccessFixture()
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(
            uid = "ums-user-1",
            accountUid = "acc-1",
            accountName = "MeshLib",
        )

        f.success()

        request.captured shouldBe CompleteRegistrationRequest(
            uid = "kc-user-1",
            email = "new@example.com",
            username = "new@example.com",
            firstName = "Ada",
            lastName = "Lovelace",
            appName = AppName.SMILEINSPECTOR,
        )
        f.notes shouldBe mapOf(
            AuthenticationSessionNotes.UMS_USER_UID to "ums-user-1",
            AuthenticationSessionNotes.ACCOUNT_UID to "acc-1",
            AuthenticationSessionNotes.ACCOUNT_NAME to "MeshLib",
        )
    }

    "a tampered account is not joined: the invitation AMS returns is the authority" {
        val f = SuccessFixture(invitedAccount = "someone-elses-account", pending = pendingInvitationsFor("new@example.com"))
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(uid = "ums-user-1")

        f.success()

        request.captured.accountUid shouldBe null
        request.captured.roleUids shouldContainExactly emptyList()
        verify(exactly = 0) { f.provider.acceptInvitation(any()) }
    }

    "an invited registration joins the invited account with the invited roles" {
        val f = SuccessFixture(pending = pendingInvitationsFor("new@example.com"))
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(
            uid = "ums-user-1",
            accountUid = "acc-1",
        )

        f.success()

        request.captured.accountUid shouldBe "acc-1"
        request.captured.roleUids shouldContainExactly listOf("role-1", "role-2")
    }

    "an invitation is accepted only after the user is actually registered" {
        val f = SuccessFixture(pending = pendingInvitationsFor("new@example.com"))
        every { f.provider.completeRegistration(any()) } returns CompleteRegistrationResponse(uid = "ums-user-1")

        f.success()

        verifyOrder {
            f.provider.completeRegistration(any())
            f.provider.acceptInvitation("inv-1")
        }
    }

    "a failed registration leaves the invitation unspent, so the person can try again" {
        val f = SuccessFixture(pending = pendingInvitationsFor("new@example.com"))
        every { f.provider.completeRegistration(any()) } throws BackendClientException("boom", statusCode = 500)

        shouldThrow<BackendClientException> { f.success() }

        verify(exactly = 0) { f.provider.acceptInvitation(any()) }
    }

    "an invitation that cannot be marked accepted does not fail a login that already succeeded" {
        val f = SuccessFixture(pending = pendingInvitationsFor("new@example.com"))
        every { f.provider.completeRegistration(any()) } returns CompleteRegistrationResponse(uid = "ums-user-1")
        every { f.provider.acceptInvitation(any()) } throws BackendClientException("boom", statusCode = 500)

        f.success()

        f.attributes[UserAttributes.ONBOARDING_TYPE] shouldBe OnboardingType.INVITATION.name
        f.attributes.shouldNotContainKey(UserAttributes.INVITATION_UID)
    }

    "a lookup failure rolls the Keycloak user back instead of registering them into nothing" {
        val f = SuccessFixture()
        every { f.provider.findPendingInvitation(any(), any()) } throws BackendClientException("boom", statusCode = 503)

        shouldThrow<BackendClientException> { f.success() }

        verify(exactly = 1) { f.users.removeUser(f.realm, f.user) }
        verify(exactly = 0) { f.provider.completeRegistration(any()) }
    }

    "success stamps the UMS link and the onboarding trail on the user, which outlive the auth session" {
        val f = SuccessFixture(pending = pendingInvitationsFor("new@example.com"))
        every { f.provider.completeRegistration(any()) } returns CompleteRegistrationResponse(
            uid = "ums-user-1",
            accountUid = "acc-1",
        )

        f.success()

        f.attributes shouldBe mapOf(
            UserAttributes.UMS_USER_UID to "ums-user-1",
            UserAttributes.ONBOARDING_TYPE to OnboardingType.INVITATION.name,
            UserAttributes.INVITATION_UID to "inv-1",
        )
    }

    "a self-registration records the onboarding type without an invitation uid" {
        val f = SuccessFixture()
        every { f.provider.completeRegistration(any()) } returns CompleteRegistrationResponse(uid = "ums-user-1")

        f.success()

        f.attributes shouldBe mapOf(
            UserAttributes.UMS_USER_UID to "ums-user-1",
            UserAttributes.ONBOARDING_TYPE to OnboardingType.SELF_REGISTRATION.name,
        )
    }

    "an address with no pending invitation is a self-registration, with no account claimed" {
        val f = SuccessFixture()
        every { f.provider.completeRegistration(any()) } returns CompleteRegistrationResponse(
            uid = "ums-user-1",
            accountUid = "acc-1",
        )

        f.success()

        f.attributes[UserAttributes.ONBOARDING_TYPE] shouldBe OnboardingType.SELF_REGISTRATION.name
        f.attributes.shouldNotContainKey(UserAttributes.INVITATION_UID)
    }

    "success brands the registration by the client login theme, which is the only brand marker in the realm" {
        val f = SuccessFixture(loginTheme = "meshinspector-login")
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(
            uid = "ums-user-1",
        )

        f.success()

        request.captured.appName shouldBe AppName.MESHINSPECTOR
    }

    "a UMS failure removes the Keycloak user, because it is already committed at this point" {
        val f = SuccessFixture()
        every { f.provider.completeRegistration(any()) } throws BackendClientException("boom", statusCode = 500)

        shouldThrow<BackendClientException> { f.success() }

        verify(exactly = 1) { f.users.removeUser(f.realm, f.user) }
        f.notes shouldBe emptyMap()
        f.attributes shouldBe emptyMap()
    }

    "a full account removes the Keycloak user and shows the limit instead of an unexpected error" {
        val f = SuccessFixture()
        every { f.provider.completeRegistration(any()) } throws BackendClientException(
            "limit",
            statusCode = 409,
            errorCode = "LIMIT_EXCEEDED",
            limit = "maxUsersPerAccount",
        )

        val thrown = shouldThrow<AuthenticationFlowException> { f.success() }

        thrown.userErrorMessage shouldBe "siAccountUsersLimitReached"
        verify(exactly = 1) { f.users.removeUser(f.realm, f.user) }
        verify(exactly = 0) { f.provider.acceptInvitation(any()) }
    }

    "a failed rollback does not mask the original failure" {
        val f = SuccessFixture()
        every { f.provider.completeRegistration(any()) } throws BackendClientException("original", statusCode = 500)
        every { f.users.removeUser(any(), any()) } throws IllegalStateException("could not remove")

        val thrown = shouldThrow<BackendClientException> { f.success() }

        thrown.message shouldBe "original"
    }

    "validate refuses a SmileInspector registration whose terms box is not ticked" {
        val f = ValidateFixture(submittedEmail = "new@example.com", termsAccepted = false)

        f.validate()

        f.rejectedWith(SignupConsent.TERMS_FIELD, SignupConsent.TERMS_REQUIRED_MESSAGE)
        f.errorEvent.captured shouldBe Errors.INVALID_REGISTRATION
        verify(exactly = 0) { f.provider.emailExists(any()) }
    }

    "validate asks no consent of a MeshInspector registration, whose page has no such box" {
        val f = ValidateFixture(submittedEmail = "new@example.com", termsAccepted = false, loginTheme = "meshinspector-login")
        every { f.provider.emailExists(any()) } returns false

        f.validate()

        verify(exactly = 1) { f.context.success() }
    }

    "success forwards both consent boxes to UMS" {
        val f = SuccessFixture(submitted = mapOf(SignupConsent.TERMS_FIELD to "on", SignupConsent.MARKETING_FIELD to "on"))
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(uid = "ums-user-1")

        f.success()

        request.captured.isConsentAccepted shouldBe true
        request.captured.marketingEmailsOptIn shouldBe true
    }

    "an unticked marketing box is sent as an opt-out" {
        val f = SuccessFixture(submitted = mapOf(SignupConsent.TERMS_FIELD to "on"))
        val request = slot<CompleteRegistrationRequest>()
        every { f.provider.completeRegistration(capture(request)) } returns CompleteRegistrationResponse(uid = "ums-user-1")

        f.success()

        request.captured.isConsentAccepted shouldBe true
        request.captured.marketingEmailsOptIn shouldBe false
    }

    "success refuses to run before registration-user-creation has made a user" {
        val f = SuccessFixture()
        every { f.context.user } returns null

        shouldThrow<IllegalStateException> { f.success() }

        verify(exactly = 0) { f.provider.completeRegistration(any()) }
    }
})

private class BuildPageFixture(
    hintedEmail: String? = null,
    invitedAccount: String? = INVITED_ACCOUNT,
    submitted: Map<String, String> = emptyMap(),
    pending: (String, String) -> InvitationResponse? = { _, _ -> null },
    loginTheme: String? = null,
) {
    val form = mockk<LoginFormsProvider>(relaxed = true)
    val formData = slot<MultivaluedMap<String, String>>()
    val provider = mockk<BackendApiProvider>()
    private val session = mockk<KeycloakSession> {
        every { getProvider(BackendApiProvider::class.java) } returns provider
    }
    private val context = mockk<FormContext>()

    init {
        val submittedData = MultivaluedHashMap<String, String>()
        submitted.forEach { (k, v) -> submittedData.add(k, v) }

        every { provider.findPendingInvitation(any(), any()) } answers { pending(firstArg(), secondArg()) }
        every { context.httpRequest } returns mockk<HttpRequest> {
            every { decodedFormParameters } returns submittedData
        }
        every { context.authenticationSession } returns mockk<AuthenticationSessionModel> {
            every { getClientNote(LOGIN_HINT_CLIENT_NOTE) } returns hintedEmail
            every { getClientNote(INVITED_ACCOUNT_CLIENT_NOTE) } returns invitedAccount
            every { client } returns mockk<ClientModel> { every { getAttribute("login_theme") } returns loginTheme }
        }
        every { form.setFormData(capture(formData)) } returns form
    }

    fun buildPage() = BackendRegistrationFormAction(session).buildPage(context, form)
}

private fun namedInvitation(accountName: String?): (String, String) -> InvitationResponse? = { accountUid, email ->
    if (accountUid == INVITED_ACCOUNT) {
        InvitationResponse(uid = "inv-1", accountUid = accountUid, email = email, status = "PENDING", accountName = accountName)
    } else {
        null
    }
}

class BackendRegistrationFormActionBuildPageTest : StringSpec({

    "a hinted registration prefills the email so the invitee cannot mistype it into a mismatch" {
        val f = BuildPageFixture(hintedEmail = "invitee@example.com")

        f.buildPage()

        f.formData.captured.getFirst(UserModel.EMAIL) shouldBe "invitee@example.com"
        verify { f.form.setAttribute("siInvitedEmail", "invitee@example.com") }
    }

    "the account name on the banner comes from the invitation AMS returned, not from the link" {
        val f = BuildPageFixture(hintedEmail = "invitee@example.com", pending = namedInvitation("Acme Clinic"))

        f.buildPage()

        verify { f.form.setAttribute("siAccountName", "Acme Clinic") }
    }

    "no banner when the auth request names no account" {
        val f = BuildPageFixture(
            hintedEmail = "invitee@example.com",
            invitedAccount = null,
            pending = namedInvitation("Acme Clinic"),
        )

        f.buildPage()

        verify(exactly = 0) { f.form.setAttribute("siAccountName", any()) }
        verify(exactly = 0) { f.provider.findPendingInvitation(any(), any()) }
    }

    "no banner when the address has no pending invitation for that account" {
        val f = BuildPageFixture(hintedEmail = "invitee@example.com", invitedAccount = "someone-elses-account")

        f.buildPage()

        verify(exactly = 0) { f.form.setAttribute("siAccountName", any()) }
    }

    "an invitation with no account name renders the form without a banner rather than an empty one" {
        val f = BuildPageFixture(hintedEmail = "invitee@example.com", pending = namedInvitation(null))

        f.buildPage()

        verify(exactly = 0) { f.form.setAttribute("siAccountName", any()) }
    }

    "a failed lookup costs the banner, not the form" {
        val f = BuildPageFixture(hintedEmail = "invitee@example.com")
        every { f.provider.findPendingInvitation(any(), any()) } throws BackendClientException("boom", statusCode = 503)

        f.buildPage()

        f.formData.captured.getFirst(UserModel.EMAIL) shouldBe "invitee@example.com"
        verify(exactly = 0) { f.form.setAttribute("siAccountName", any()) }
    }

    "a re-render after a validation error keeps what the user typed instead of resetting the form" {
        val f = BuildPageFixture(
            hintedEmail = "invitee@example.com",
            submitted = mapOf(UserModel.EMAIL to "typo@example.com", UserModel.FIRST_NAME to "Half"),
        )

        f.buildPage()

        verify(exactly = 0) { f.form.setFormData(any()) }
    }

    "a blank hint is treated as no hint rather than prefilling an empty address" {
        val f = BuildPageFixture(hintedEmail = "   ")

        f.buildPage()

        verify(exactly = 0) { f.form.setFormData(any()) }
        verify(exactly = 0) { f.form.setAttribute("siInvitedEmail", any()) }
        verify(exactly = 0) { f.form.setAttribute("siAccountName", any()) }
    }

    "a registration nobody was invited to leaves the form untouched" {
        val f = BuildPageFixture(hintedEmail = null)

        f.buildPage()

        verify(exactly = 0) { f.form.setFormData(any()) }
        verify(exactly = 0) { f.form.setAttribute("siInvitedEmail", any()) }
        verify(exactly = 0) { f.form.setAttribute("siAccountName", any()) }
    }

    "a SmileInspector page shows the consent boxes and keeps their state across a failed submit" {
        val f = BuildPageFixture(submitted = mapOf(SignupConsent.MARKETING_FIELD to "on"))

        f.buildPage()

        verify { f.form.setAttribute("siConsentRequired", true) }
        verify { f.form.setAttribute("siTermsAccepted", false) }
        verify { f.form.setAttribute("siMarketingOptIn", true) }
    }

    "a MeshInspector page shows no consent boxes" {
        val f = BuildPageFixture(loginTheme = "meshinspector-login")

        f.buildPage()

        verify(exactly = 0) { f.form.setAttribute("siConsentRequired", any()) }
    }
})
