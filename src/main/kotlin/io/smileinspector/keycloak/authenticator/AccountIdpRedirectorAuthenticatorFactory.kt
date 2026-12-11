package io.smileinspector.keycloak.authenticator

import org.keycloak.Config
import org.keycloak.authentication.Authenticator
import org.keycloak.authentication.AuthenticatorFactory
import org.keycloak.models.AuthenticationExecutionModel
import org.keycloak.models.KeycloakSession
import org.keycloak.models.KeycloakSessionFactory
import org.keycloak.provider.ProviderConfigProperty

class AccountIdpRedirectorAuthenticatorFactory : AuthenticatorFactory {

    override fun create(session: KeycloakSession): Authenticator = AccountIdpRedirectorAuthenticator()

    override fun init(config: Config.Scope) = Unit

    override fun postInit(factory: KeycloakSessionFactory) = Unit

    override fun close() = Unit

    override fun getId(): String = PROVIDER_ID

    override fun getDisplayType(): String = "SmileInspector Account IdP Redirector"

    override fun getReferenceCategory(): String? = null

    override fun isConfigurable(): Boolean = false

    override fun getRequirementChoices(): Array<AuthenticationExecutionModel.Requirement> = REQUIREMENT_CHOICES

    override fun isUserSetupAllowed(): Boolean = false

    override fun getHelpText(): String =
        "Sends the browser straight to the identity provider named by the client's si.external.idp attribute. " +
            "Bound as the browser flow override of an account's embed client."

    override fun getConfigProperties(): List<ProviderConfigProperty> = emptyList()

    companion object {
        const val PROVIDER_ID = "si-account-idp-redirector"

        private val REQUIREMENT_CHOICES = arrayOf(
            AuthenticationExecutionModel.Requirement.REQUIRED,
            AuthenticationExecutionModel.Requirement.DISABLED,
        )
    }
}
