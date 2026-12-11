package io.smileinspector.keycloak.registration

import org.keycloak.Config
import org.keycloak.authentication.FormAction
import org.keycloak.authentication.FormActionFactory
import org.keycloak.models.AuthenticationExecutionModel
import org.keycloak.models.KeycloakSession
import org.keycloak.models.KeycloakSessionFactory
import org.keycloak.provider.ProviderConfigProperty

class BackendRegistrationFormActionFactory : FormActionFactory {

    override fun create(session: KeycloakSession): FormAction = BackendRegistrationFormAction(session)

    override fun init(config: Config.Scope) = Unit

    override fun postInit(factory: KeycloakSessionFactory) = Unit

    override fun close() = Unit

    override fun getId(): String = PROVIDER_ID

    override fun getDisplayType(): String = "SmileInspector Backend Registration"

    override fun getReferenceCategory(): String? = null

    override fun isConfigurable(): Boolean = false

    override fun getRequirementChoices(): Array<AuthenticationExecutionModel.Requirement> = REQUIREMENT_CHOICES

    override fun isUserSetupAllowed(): Boolean = false

    override fun getHelpText(): String =
        "Creates the SmileInspector user record in the backend as part of Keycloak registration."

    override fun getConfigProperties(): List<ProviderConfigProperty> = emptyList()

    companion object {
        const val PROVIDER_ID = "si-ums-registration"

        private val REQUIREMENT_CHOICES = arrayOf(
            AuthenticationExecutionModel.Requirement.REQUIRED,
            AuthenticationExecutionModel.Requirement.DISABLED,
        )
    }
}
