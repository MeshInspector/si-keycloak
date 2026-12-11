package io.smileinspector.keycloak.registration

import io.smileinspector.keycloak.integration.backend.BackendApiProvider
import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import io.smileinspector.keycloak.integration.backend.dto.AppName
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationRequest
import io.smileinspector.keycloak.invitation.INVITED_ACCOUNT_CLIENT_NOTE
import io.smileinspector.keycloak.invitation.InvitationCheck
import io.smileinspector.keycloak.invitation.Invitations
import io.smileinspector.keycloak.invitation.LOGIN_HINT_CLIENT_NOTE
import io.smileinspector.keycloak.session.AuthenticationSessionNotes
import io.smileinspector.keycloak.user.UserAttributes
import jakarta.ws.rs.core.MultivaluedHashMap
import org.jboss.logging.Logger
import org.keycloak.authentication.AuthenticationFlowError
import org.keycloak.authentication.AuthenticationFlowException
import org.keycloak.authentication.FormAction
import org.keycloak.authentication.FormContext
import org.keycloak.authentication.ValidationContext
import org.keycloak.events.Errors
import org.keycloak.forms.login.LoginFormsProvider
import org.keycloak.models.KeycloakSession
import org.keycloak.models.RealmModel
import org.keycloak.models.UserModel
import org.keycloak.models.utils.FormMessage
import org.keycloak.services.messages.Messages
import org.keycloak.services.validation.Validation

class BackendRegistrationFormAction(
    private val session: KeycloakSession,
) : FormAction {

    private val logger = Logger.getLogger(BackendRegistrationFormAction::class.java)

    override fun buildPage(context: FormContext, form: LoginFormsProvider) {
        val authSession = context.authenticationSession
        if (SignupConsent.required(authSession)) {
            val consent = SignupConsent.fromForm(context.httpRequest.decodedFormParameters)
            form.setAttribute("siConsentRequired", true)
            form.setAttribute("siTermsAccepted", consent.termsAccepted)
            form.setAttribute("siMarketingOptIn", consent.marketingOptIn)
        }
        val invitedEmail = authSession.getClientNote(LOGIN_HINT_CLIENT_NOTE)?.trim()
        if (invitedEmail.isNullOrBlank()) {
            return
        }
        form.setAttribute("siInvitedEmail", invitedEmail)

        if (context.httpRequest.decodedFormParameters.isEmpty()) {
            form.setFormData(MultivaluedHashMap<String, String>().apply { add(UserModel.EMAIL, invitedEmail) })
        }

        // The account name comes from the invitation AMS returns, never from the link, whose accountName is
        // text chosen by whoever sent it and is rendered on the page.
        val accountUid = authSession.getClientNote(INVITED_ACCOUNT_CLIENT_NOTE)?.trim()
        if (accountUid.isNullOrBlank()) {
            return
        }
        val invitation = try {
            session.getProvider(BackendApiProvider::class.java).findPendingInvitation(accountUid, invitedEmail)
        } catch (e: Exception) {
            logger.warnf(e, "Could not read the invitation for %s, rendering the form without the banner", invitedEmail)
            null
        }
        invitation?.accountName?.takeIf { it.isNotBlank() }?.let { form.setAttribute("siAccountName", it) }
    }

    override fun validate(context: ValidationContext) {
        val formData = context.httpRequest.decodedFormParameters
        val email = formData.getFirst(UserModel.EMAIL)?.trim()
        val errors = mutableListOf<FormMessage>()

        if (email.isNullOrBlank() || !Validation.isEmailValid(email)) {
            errors.add(FormMessage(UserModel.EMAIL, Messages.INVALID_EMAIL))
            context.error(Errors.INVALID_REGISTRATION)
            context.validationError(formData, errors)
            return
        }

        if (SignupConsent.required(context.authenticationSession) && !SignupConsent.fromForm(formData).termsAccepted) {
            errors.add(FormMessage(SignupConsent.TERMS_FIELD, SignupConsent.TERMS_REQUIRED_MESSAGE))
            context.error(Errors.INVALID_REGISTRATION)
            context.validationError(formData, errors)
            return
        }

        val invitationCheck = try {
            Invitations.check(session, context.authenticationSession, email)
        } catch (e: Exception) {
            logger.errorf(e, "Could not resolve the invitation for %s", email)
            errors.add(FormMessage(null, "siRegistrationUnavailable"))
            context.error(Errors.INVALID_REGISTRATION)
            context.validationError(formData, errors)
            return
        }

        if (invitationCheck is InvitationCheck.EmailMismatch) {
            errors.add(
                FormMessage(
                    UserModel.EMAIL,
                    "siInvitationEmailMismatch",
                    invitationCheck.authenticatedEmail,
                    invitationCheck.invitedEmail,
                ),
            )
            context.error(Errors.INVALID_REGISTRATION)
            context.validationError(formData, errors)
            return
        }

        val emailExists = try {
            session.getProvider(BackendApiProvider::class.java).emailExists(email)
        } catch (e: BackendClientException) {
            logger.errorf(e, "Could not check whether %s is already registered", email)
            errors.add(FormMessage(null, "siRegistrationUnavailable"))
            context.error(Errors.INVALID_REGISTRATION)
            context.validationError(formData, errors)
            return
        }

        if (emailExists) {
            errors.add(FormMessage(UserModel.EMAIL, Messages.EMAIL_EXISTS))
            context.error(Errors.EMAIL_IN_USE)
            context.validationError(formData, errors)
            return
        }

        context.success()
    }

    override fun success(context: FormContext) {
        val user = context.user
            ?: error("si-ums-registration must run after registration-user-creation: no user in the context")
        val authSession = context.authenticationSession

        val email = user.email
            ?: error("si-ums-registration must run after registration-user-creation: no email on the user")

        // Resolved again rather than carried over from validate(): a note between the two is one more thing
        // that can disagree with AMS.
        val invitationCheck = try {
            Invitations.check(session, authSession, email)
        } catch (e: Exception) {
            logger.errorf(e, "Could not resolve the invitation for %s; removing the Keycloak user", user.id)
            removeUser(context, user)
            throw e
        }
        Invitations.rememberAccount(authSession, invitationCheck)
        val invitation = (invitationCheck as? InvitationCheck.Invited)?.invitation

        val consent = SignupConsent.fromForm(context.httpRequest.decodedFormParameters)
        val request = CompleteRegistrationRequest(
            uid = user.id,
            email = user.email,
            username = user.username ?: user.email,
            firstName = user.firstName,
            lastName = user.lastName,
            appName = AppName.forLoginTheme(authSession.client?.getAttribute(AppName.LOGIN_THEME_ATTRIBUTE)),
            accountUid = invitation?.accountUid,
            roleUids = invitation?.roleUids ?: emptyList(),
            isConsentAccepted = consent.termsAccepted,
            marketingEmailsOptIn = consent.marketingOptIn,
        )

        val completeRegistrationRequest = try {
            session.getProvider(BackendApiProvider::class.java).completeRegistration(request)
        } catch (e: Exception) {
            logger.errorf(e, "UMS registration failed for %s; removing the Keycloak user", user.id)
            removeUser(context, user)
            if (e is BackendClientException && e.isUsersLimitReached()) {
                throw AuthenticationFlowException(
                    AuthenticationFlowError.GENERIC_AUTHENTICATION_ERROR,
                    e.message,
                    "siAccountUsersLimitReached",
                )
            }
            throw e
        }

        authSession.setAuthNote(AuthenticationSessionNotes.UMS_USER_UID, completeRegistrationRequest.uid)
        authSession.setAuthNote(AuthenticationSessionNotes.ACCOUNT_UID, completeRegistrationRequest.accountUid)
        authSession.setAuthNote(AuthenticationSessionNotes.ACCOUNT_NAME, completeRegistrationRequest.accountName)

        completeRegistrationRequest.uid?.let { user.setSingleAttribute(UserAttributes.UMS_USER_UID, it) }
        user.setSingleAttribute(UserAttributes.ONBOARDING_TYPE, Invitations.onboardingType(invitationCheck))
        Invitations.accept(session, invitationCheck, user)
    }

    private fun removeUser(context: FormContext, user: UserModel) {
        runCatching { session.users().removeUser(context.realm, user) }
            .onFailure { logger.errorf(it, "Could not remove Keycloak user %s", user.id) }
    }

    override fun requiresUser(): Boolean = false

    override fun configuredFor(session: KeycloakSession, realm: RealmModel, user: UserModel): Boolean = true

    override fun setRequiredActions(session: KeycloakSession, realm: RealmModel, user: UserModel) = Unit

    override fun close() = Unit
}
