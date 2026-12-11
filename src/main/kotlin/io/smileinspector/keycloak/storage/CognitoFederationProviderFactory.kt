package io.smileinspector.keycloak.storage

import io.smileinspector.keycloak.config.ExtensionConfig
import io.smileinspector.keycloak.integration.auth.AuthApiClient
import org.keycloak.Config
import org.keycloak.component.ComponentModel
import org.keycloak.models.KeycloakSession
import org.keycloak.storage.UserStorageProviderFactory

class CognitoFederationProviderFactory : UserStorageProviderFactory<CognitoFederationProvider> {

    private lateinit var authApiClient: AuthApiClient

    override fun init(config: Config.Scope) {
        authApiClient = AuthApiClient(ExtensionConfig.from(config))
    }

    override fun create(session: KeycloakSession, model: ComponentModel): CognitoFederationProvider =
        CognitoFederationProvider(session, model, authApiClient)

    override fun getId(): String = PROVIDER_ID

    override fun getHelpText(): String =
        "Authenticates users who still live only in Cognito by validating their password against the auth " +
            "api, then imports them into Keycloak with the Cognito sub as their id."

    companion object {
        const val PROVIDER_ID = "si-cognito-federation"
    }
}
