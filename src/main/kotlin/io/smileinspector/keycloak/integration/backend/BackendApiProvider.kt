package io.smileinspector.keycloak.integration.backend

import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationRequest
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationResponse
import io.smileinspector.keycloak.integration.backend.dto.InvitationResponse
import io.smileinspector.keycloak.integration.backend.dto.LookupByEmailResponse
import org.keycloak.provider.Provider

interface BackendApiProvider : Provider {

    fun findPendingInvitation(accountUid: String, email: String): InvitationResponse?

    fun acceptInvitation(invitationUid: String)

    fun completeRegistration(request: CompleteRegistrationRequest): CompleteRegistrationResponse

    fun emailExists(email: String): Boolean

    fun lookupByEmail(email: String): LookupByEmailResponse?
}
