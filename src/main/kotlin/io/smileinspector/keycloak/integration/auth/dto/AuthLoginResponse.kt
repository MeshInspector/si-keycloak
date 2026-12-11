package io.smileinspector.keycloak.integration.auth.dto

data class AuthLoginResponse(
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val expiresIn: Long? = null,
)
