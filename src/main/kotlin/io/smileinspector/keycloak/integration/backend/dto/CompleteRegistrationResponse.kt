package io.smileinspector.keycloak.integration.backend.dto

data class CompleteRegistrationResponse(
    val uid: String? = null,
    val accountUid: String? = null,
    val accountName: String? = null,
)
