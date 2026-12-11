package io.smileinspector.keycloak.integration.backend

import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import io.smileinspector.keycloak.integration.backend.client.BackendHttpClient
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationRequest
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationResponse
import io.smileinspector.keycloak.integration.backend.dto.EmailExistsRequest
import io.smileinspector.keycloak.integration.backend.dto.EmailExistsResponse
import io.smileinspector.keycloak.integration.backend.dto.InvitationListResponse
import io.smileinspector.keycloak.integration.backend.dto.InvitationResponse
import io.smileinspector.keycloak.integration.backend.dto.LookupByEmailRequest
import io.smileinspector.keycloak.integration.backend.dto.LookupByEmailResponse
import org.keycloak.models.KeycloakSession

// AMS, not UMS: both sit behind the one host SI_UMS_BASE_URL points at.
private const val INVITATIONS_PATH = "/v1/invitations"
private const val PENDING_STATUS = "PENDING"
// The general-purpose endpoint takes uid from the body as the IdP subject and creates the account and
// billing profile; /v1/keycloak/registrations was designed but never built.
private const val REGISTRATIONS_PATH = "/v1/users/actions/register"
private const val EMAIL_EXISTS_PATH = "/v1/keycloak/users/exists-by-email"
private const val LOOKUP_BY_EMAIL_PATH = "/v1/keycloak/users/lookup-by-email"

class BackendApiProviderImpl(
    private val session: KeycloakSession,
    private val client: BackendHttpClient,
) : BackendApiProvider {

    // Both filters are required: AMS queries by email and then keeps only rows matching accountUid, and a
    // null accountUid stringifies to "null", which filters every row out.
    override fun findPendingInvitation(accountUid: String, email: String): InvitationResponse? =
        client.get(
            INVITATIONS_PATH,
            mapOf("accountUid" to accountUid, "email" to email, "status" to PENDING_STATUS),
            InvitationListResponse::class.java,
        ).items.firstOrNull {
            it.status == PENDING_STATUS && !it.uid.isNullOrBlank() && it.accountUid == accountUid
        }

    // AMS's accept takes no body but does consume JSON, and answers with the invitation.
    override fun acceptInvitation(invitationUid: String) {
        client.post(
            "$INVITATIONS_PATH/$invitationUid/accept",
            emptyMap<String, String>(),
            InvitationResponse::class.java,
        )
    }

    override fun completeRegistration(request: CompleteRegistrationRequest): CompleteRegistrationResponse =
        client.post(REGISTRATIONS_PATH, request, CompleteRegistrationResponse::class.java)

    override fun emailExists(email: String): Boolean =
        client.post(EMAIL_EXISTS_PATH, EmailExistsRequest(email), EmailExistsResponse::class.java).exists

    override fun lookupByEmail(email: String): LookupByEmailResponse? =
        try {
            client.post(LOOKUP_BY_EMAIL_PATH, LookupByEmailRequest(email), LookupByEmailResponse::class.java)
        } catch (e: BackendClientException) {
            if (e.statusCode == 404) null else throw e
        }

    override fun close() = Unit
}
