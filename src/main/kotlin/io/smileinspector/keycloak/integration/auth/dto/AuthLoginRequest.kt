package io.smileinspector.keycloak.integration.auth.dto

data class AuthLoginRequest(
    val login: String? = null,
    val password: String? = null,
)
