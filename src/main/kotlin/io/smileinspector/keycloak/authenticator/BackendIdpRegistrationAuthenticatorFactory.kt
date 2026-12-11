package io.smileinspector.keycloak.authenticator

import org.keycloak.Config
import org.keycloak.authentication.Authenticator
import org.keycloak.authentication.AuthenticatorFactory
import org.keycloak.models.AuthenticationExecutionModel
import org.keycloak.models.KeycloakSession
import org.keycloak.models.KeycloakSessionFactory
import org.keycloak.provider.ProviderConfigProperty

class BackendIdpRegistrationAuthenticatorFactory : AuthenticatorFactory {

    override fun create(session: KeycloakSession): Authenticator = BackendIdpRegistrationAuthenticator(session)

    override fun init(config: Config.Scope) = Unit

    override fun postInit(factory: KeycloakSessionFactory) = Unit

    override fun close() = Unit

    override fun getId(): String = PROVIDER_ID

    override fun getDisplayType(): String = "SmileInspector Backend IdP Registration"

    override fun getReferenceCategory(): String? = null

    override fun isConfigurable(): Boolean = false

    override fun getRequirementChoices(): Array<AuthenticationExecutionModel.Requirement> = REQUIREMENT_CHOICES

    override fun isUserSetupAllowed(): Boolean = false

    override fun getHelpText(): String =
        "Creates the backend users row for someone signing up through an identity provider. Belongs at the top " +
            "level of first broker login, after the user creation or linking sub-flow."

    override fun getConfigProperties(): List<ProviderConfigProperty> = emptyList()

    companion object {
        const val PROVIDER_ID = "si-ums-broker-registration"

        private val REQUIREMENT_CHOICES = arrayOf(
            AuthenticationExecutionModel.Requirement.REQUIRED,
            AuthenticationExecutionModel.Requirement.DISABLED,
        )
    }
}
