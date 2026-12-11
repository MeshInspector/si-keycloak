package io.smileinspector.keycloak.invitation

import io.smileinspector.keycloak.integration.backend.BackendApiProvider
import io.smileinspector.keycloak.integration.backend.dto.InvitationResponse
import io.smileinspector.keycloak.session.AuthenticationSessionNotes
import io.smileinspector.keycloak.session.OnboardingType
import io.smileinspector.keycloak.user.UserAttributes
import org.jboss.logging.Logger
import org.keycloak.models.KeycloakSession
import org.keycloak.models.UserModel
import org.keycloak.sessions.AuthenticationSessionModel

const val LOGIN_HINT_CLIENT_NOTE = "login_hint"

// An unknown query parameter on the auth request survives as a client note under this prefix, across the
// round-trip out to google and back. Keycloak keeps at most five of them and drops the rest silently.
const val INVITED_ACCOUNT_CLIENT_NOTE = "client_request_param_accountUid"

sealed interface InvitationCheck {

    data class Invited(val invitation: InvitationResponse) : InvitationCheck

    data object NotInvited : InvitationCheck

    data class EmailMismatch(val invitedEmail: String, val authenticatedEmail: String) : InvitationCheck
}

object Invitations {

    private val logger = Logger.getLogger(Invitations::class.java)

    fun check(
        session: KeycloakSession,
        authSession: AuthenticationSessionModel,
        email: String,
    ): InvitationCheck {
        // The account is only ever a filter: what AMS answers with is the authority, so a tampered value
        // yields no invitation rather than access to someone else's account.
        val accountUid = authSession.getClientNote(INVITED_ACCOUNT_CLIENT_NOTE)?.trim()
        if (accountUid.isNullOrBlank()) {
            return InvitationCheck.NotInvited
        }

        val ums = session.getProvider(BackendApiProvider::class.java)
        val invitation = ums.findPendingInvitation(accountUid, email)
        if (invitation != null) {
            return InvitationCheck.Invited(invitation)
        }

        val hinted = authSession.getClientNote(LOGIN_HINT_CLIENT_NOTE)?.trim()
        if (!hinted.isNullOrBlank() && !hinted.equals(email, ignoreCase = true) &&
            ums.findPendingInvitation(accountUid, hinted) != null
        ) {
            return InvitationCheck.EmailMismatch(invitedEmail = hinted, authenticatedEmail = email)
        }

        return InvitationCheck.NotInvited
    }

    fun onboardingType(invitationCheck: InvitationCheck): String = when (invitationCheck) {
        is InvitationCheck.Invited -> OnboardingType.INVITATION.name
        else -> OnboardingType.SELF_REGISTRATION.name
    }

    // Accept is irreversible and AMS cannot re-open an invitation, so it runs last. A failure leaves the
    // invitation PENDING, which is bookkeeping only and must not fail the login.
    fun accept(session: KeycloakSession, invitationCheck: InvitationCheck, user: UserModel) {
        val invitation = (invitationCheck as? InvitationCheck.Invited)?.invitation ?: return
        val uid = invitation.uid ?: return
        try {
            session.getProvider(BackendApiProvider::class.java).acceptInvitation(uid)
        } catch (e: Exception) {
            logger.errorf(
                e,
                "User %s joined account %s but invitation %s could not be marked accepted",
                user.id,
                invitation.accountUid,
                invitation.uid,
            )
            return
        }
        user.setSingleAttribute(UserAttributes.INVITATION_UID, uid)
    }

    fun rememberAccount(authSession: AuthenticationSessionModel, invitationCheck: InvitationCheck) {
        val invitation = (invitationCheck as? InvitationCheck.Invited)?.invitation ?: return
        invitation.uid?.let { authSession.setAuthNote(AuthenticationSessionNotes.INVITATION_UID, it) }
        authSession.setAuthNote(AuthenticationSessionNotes.INVITATION_EMAIL, invitation.email)
        authSession.setAuthNote(AuthenticationSessionNotes.INVITATION_ROLE_UIDS, invitation.roleUids.joinToString(","))
    }
}
