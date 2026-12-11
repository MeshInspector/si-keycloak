package io.smileinspector.keycloak.event

import org.keycloak.Config
import org.keycloak.events.EventListenerProvider
import org.keycloak.events.EventListenerProviderFactory
import org.keycloak.models.KeycloakSession
import org.keycloak.models.KeycloakSessionFactory

class SmileInspectorEventListenerFactory : EventListenerProviderFactory {

    override fun create(session: KeycloakSession): EventListenerProvider = SmileInspectorEventListener(session)

    override fun init(config: Config.Scope) = Unit

    override fun postInit(factory: KeycloakSessionFactory) = Unit

    override fun close() = Unit

    override fun getId(): String = PROVIDER_ID

    companion object {
        const val PROVIDER_ID = "si-event-listener"
    }
}
