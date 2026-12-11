package io.smileinspector.keycloak.integration.backend

import io.smileinspector.keycloak.config.ExtensionConfig
import io.smileinspector.keycloak.integration.backend.client.BackendHttpClient
import io.smileinspector.keycloak.integration.backend.client.BackendServiceTokenProvider
import org.keycloak.Config
import org.keycloak.models.KeycloakSession
import org.keycloak.models.KeycloakSessionFactory
import org.keycloak.provider.ProviderFactory

class BackendApiProviderFactory : ProviderFactory<BackendApiProvider> {

    private lateinit var config: ExtensionConfig
    private lateinit var client: BackendHttpClient

    override fun create(session: KeycloakSession): BackendApiProvider =
        BackendApiProviderImpl(session, client)

    override fun init(scope: Config.Scope) {
        config = ExtensionConfig.from(scope)
        client = BackendHttpClient(config, BackendServiceTokenProvider(config))
    }

    override fun postInit(factory: KeycloakSessionFactory) = Unit

    override fun close() = Unit

    override fun getId(): String = PROVIDER_ID

    companion object {
        const val PROVIDER_ID = "si-backend-api"
    }
}
