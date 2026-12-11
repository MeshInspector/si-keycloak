package io.smileinspector.keycloak.email

import org.keycloak.email.EmailTemplateProvider
import org.keycloak.email.freemarker.FreeMarkerEmailTemplateProviderFactory
import org.keycloak.models.KeycloakSession

class SiEmailTemplateProviderFactory : FreeMarkerEmailTemplateProviderFactory() {

    override fun create(session: KeycloakSession): EmailTemplateProvider = SiEmailTemplateProvider(session)

    override fun getId(): String = ID

    companion object {
        const val ID = "si-freemarker"
    }
}
