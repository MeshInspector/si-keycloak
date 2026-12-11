package io.smileinspector.keycloak.integration.backend.client

class BackendClientException(
    message: String,
    val statusCode: Int? = null,
    val responseBody: String? = null,
    cause: Throwable? = null,
    val errorCode: String? = null,
    val limit: String? = null,
) : RuntimeException(message, cause) {

    fun isUsersLimitReached(): Boolean = errorCode == "LIMIT_EXCEEDED" && limit == "maxUsersPerAccount"
}
