package io.smileinspector.keycloak.integration.backend.client

import io.smileinspector.keycloak.config.ExtensionConfig

class BackendServiceTokenProvider(
    private val config: ExtensionConfig,
) {

    fun currentToken(): String = requireNotNull(config.umsApiToken) {
        "The ums api token is not configured; set ${ExtensionConfig.ENV_UMS_API_TOKEN}"
    }

    fun invalidate() = Unit
}
