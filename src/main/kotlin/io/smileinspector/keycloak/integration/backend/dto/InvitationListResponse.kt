package io.smileinspector.keycloak.integration.backend.dto

data class InvitationListResponse(
    val items: List<InvitationResponse> = emptyList(),
)
