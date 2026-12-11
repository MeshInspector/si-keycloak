package io.smileinspector.keycloak.integration.backend.dto

data class InvitationResponse(
    val uid: String? = null,
    val accountUid: String? = null,
    val email: String? = null,
    val status: String? = null,
    val accountName: String? = null,
    val roleUids: List<String> = emptyList(),
)
