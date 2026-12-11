package io.smileinspector.keycloak.desktop

import io.smileinspector.keycloak.config.ExtensionConfig
import org.keycloak.Config
import org.keycloak.models.KeycloakSession
import org.keycloak.models.KeycloakSessionFactory
import org.keycloak.services.resource.RealmResourceProvider
import org.keycloak.services.resource.RealmResourceProviderFactory

class DesktopAuthResourceProviderFactory : RealmResourceProviderFactory {

    @Volatile
    private var config: ExtensionConfig = ExtensionConfig.from(Config.scope(PROVIDER_ID))

    override fun create(session: KeycloakSession): RealmResourceProvider =
        DesktopAuthResourceProvider(session, config)

    override fun init(scope: Config.Scope) {
        config = ExtensionConfig.from(scope)
    }

    override fun postInit(factory: KeycloakSessionFactory) = Unit

    override fun close() = Unit

    override fun getId(): String = PROVIDER_ID

    companion object {
        const val PROVIDER_ID = "desktop-auth"
    }
}
