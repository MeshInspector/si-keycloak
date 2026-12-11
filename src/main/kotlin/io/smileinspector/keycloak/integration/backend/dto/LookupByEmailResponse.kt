package io.smileinspector.keycloak.integration.backend.dto

data class LookupByEmailResponse(
    val uid: String? = null,
    val email: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val disabled: Boolean = false,
)
