package io.smileinspector.keycloak.authenticator

import io.smileinspector.keycloak.idp.ExternalIdp
import io.smileinspector.keycloak.integration.backend.BackendApiProvider
import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import io.smileinspector.keycloak.integration.backend.dto.AppName
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationRequest
import io.smileinspector.keycloak.invitation.InvitationCheck
import io.smileinspector.keycloak.invitation.Invitations
import io.smileinspector.keycloak.registration.SignupConsent
import io.smileinspector.keycloak.session.AuthenticationSessionNotes
import io.smileinspector.keycloak.session.OnboardingType
import io.smileinspector.keycloak.user.UserAttributes
import jakarta.ws.rs.core.Response
import org.jboss.logging.Logger
import org.keycloak.authentication.AuthenticationFlowContext
import org.keycloak.authentication.AuthenticationFlowError
import org.keycloak.authentication.Authenticator
import org.keycloak.authentication.authenticators.broker.AbstractIdpAuthenticator
import org.keycloak.models.KeycloakSession
import org.keycloak.models.RealmModel
import org.keycloak.models.UserModel

class BackendIdpRegistrationAuthenticator(
    private val session: KeycloakSession,
) : Authenticator {

    private val logger = Logger.getLogger(BackendIdpRegistrationAuthenticator::class.java)

    override fun authenticate(context: AuthenticationFlowContext) {
        val user = context.user
        if (user == null) {
            logger.error("si-ums-broker-registration must run after the user creation or linking sub-flow")
            fail(context, AuthenticationFlowError.INTERNAL_ERROR)
            return
        }

        val email = user.email
        if (email.isNullOrBlank()) {
            logger.errorf("The broker returned no email for %s; UMS keys users by it", user.id)
            fail(context, AuthenticationFlowError.INVALID_USER)
            return
        }

        val ums = session.getProvider(BackendApiProvider::class.java)

        val existingUser = try {
            ums.lookupByEmail(email)
        } catch (e: Exception) {
            logger.errorf(e, "Could not check whether %s is already known to UMS", email)
            fail(context, AuthenticationFlowError.INTERNAL_ERROR)
            return
        }

        if (existingUser != null) {
            // The token's sub is this id and the API matches it against users.uid, so a mismatch means
            // every /v1/** call will 401.
            if (existingUser.uid != user.id) {
                logger.errorf(
                    "UMS knows %s as %s but keycloak created %s; refusing to link a user whose token will not validate",
                    email,
                    existingUser.uid,
                    user.id,
                )
                fail(context, AuthenticationFlowError.INTERNAL_ERROR)
                return
            }
            user.setSingleAttribute(UserAttributes.UMS_USER_UID, user.id)
            context.success()
            return
        }

        val invitationCheck = try {
            Invitations.check(session, context.authenticationSession, email)
        } catch (e: Exception) {
            logger.errorf(e, "Could not resolve the invitation for %s", email)
            fail(context, AuthenticationFlowError.INTERNAL_ERROR)
            return
        }

        if (invitationCheck is InvitationCheck.EmailMismatch) {
            logger.warnf(
                "Signed in as %s but the pending invitation is for %s; refusing to register into an account of their own",
                invitationCheck.authenticatedEmail,
                invitationCheck.invitedEmail,
            )
            removeUserIfThisFlowCreatedIt(context, user)
            failWith(
                context,
                AuthenticationFlowError.INVALID_USER,
                "siInvitationEmailMismatch",
                invitationCheck.authenticatedEmail,
                invitationCheck.invitedEmail,
            )
            return
        }

        Invitations.rememberAccount(context.authenticationSession, invitationCheck)
        val invitation = (invitationCheck as? InvitationCheck.Invited)?.invitation
        val idpAccountUid = if (invitation == null) {
            ExternalIdp.accountUidOfBrokeringIdp(session, context.authenticationSession)
        } else {
            null
        }

        val consent = SignupConsent.fromCookie(session)
        val request = CompleteRegistrationRequest(
            uid = user.id,
            email = email,
            username = user.username ?: email,
            firstName = user.firstName,
            lastName = user.lastName,
            appName = AppName.forLoginTheme(context.authenticationSession.client?.getAttribute(AppName.LOGIN_THEME_ATTRIBUTE)),
            accountUid = invitation?.accountUid ?: idpAccountUid,
            roleUids = invitation?.roleUids ?: emptyList(),
            isConsentAccepted = consent.termsAccepted,
            marketingEmailsOptIn = consent.marketingOptIn,
        )

        val response = try {
            ums.completeRegistration(request)
        } catch (e: Exception) {
            // First broker login never runs again once the identity is linked, so a user left with no UMS
            // row would be stranded permanently.
            logger.errorf(e, "UMS registration failed for %s", user.id)
            removeUserIfThisFlowCreatedIt(context, user)
            if (e is BackendClientException && e.isUsersLimitReached()) {
                failWith(context, AuthenticationFlowError.GENERIC_AUTHENTICATION_ERROR, "siAccountUsersLimitReached")
            } else {
                fail(context, AuthenticationFlowError.INTERNAL_ERROR)
            }
            return
        }

        response.uid?.let { user.setSingleAttribute(UserAttributes.UMS_USER_UID, it) }
        val onboardingType = if (idpAccountUid != null) OnboardingType.EXTERNAL_IDP.name else Invitations.onboardingType(invitationCheck)
        user.setSingleAttribute(UserAttributes.ONBOARDING_TYPE, onboardingType)
        Invitations.accept(session, invitationCheck, user)
        context.authenticationSession.setAuthNote(AuthenticationSessionNotes.UMS_USER_UID, response.uid)
        context.authenticationSession.setAuthNote(AuthenticationSessionNotes.ACCOUNT_UID, response.accountUid)
        context.authenticationSession.setAuthNote(AuthenticationSessionNotes.ACCOUNT_NAME, response.accountName)
        context.success()
    }

    override fun action(context: AuthenticationFlowContext) = context.success()

    override fun requiresUser(): Boolean = true

    override fun configuredFor(session: KeycloakSession, realm: RealmModel, user: UserModel): Boolean = true

    override fun setRequiredActions(session: KeycloakSession, realm: RealmModel, user: UserModel) = Unit

    override fun close() = Unit

    private fun fail(context: AuthenticationFlowContext, error: AuthenticationFlowError) {
        val page: Response = context.form()
            .setError("siRegistrationUnavailable")
            .createErrorPage(Response.Status.INTERNAL_SERVER_ERROR)
        context.failure(error, page)
    }

    private fun failWith(
        context: AuthenticationFlowContext,
        error: AuthenticationFlowError,
        message: String,
        vararg params: Any,
    ) {
        val page: Response = context.form()
            .setError(message, *params)
            .createErrorPage(Response.Status.BAD_REQUEST)
        context.failure(error, page)
    }

    // EXISTING_USER_INFO marks a pre-existing account this flow only linked, and deleting one of those
    // would destroy a real user.
    private fun removeUserIfThisFlowCreatedIt(context: AuthenticationFlowContext, user: UserModel) {
        if (context.authenticationSession.getAuthNote(AbstractIdpAuthenticator.EXISTING_USER_INFO) != null) {
            logger.infof("Keeping the pre-existing account %s", user.id)
            return
        }
        runCatching { session.users().removeUser(context.realm, user) }
            .onFailure { logger.errorf(it, "Could not remove keycloak user %s", user.id) }
    }
}
