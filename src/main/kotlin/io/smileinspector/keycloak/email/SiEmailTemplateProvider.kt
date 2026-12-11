package io.smileinspector.keycloak.email

import org.keycloak.email.freemarker.FreeMarkerEmailTemplateProvider
import org.keycloak.models.KeycloakSession

class SiEmailTemplateProvider(session: KeycloakSession) : FreeMarkerEmailTemplateProvider(session) {

    override fun processTemplate(
        subjectKey: String,
        subjectAttributes: List<Any>,
        template: String,
        attributes: MutableMap<String, Any>,
    ): EmailTemplate {
        val meshInspector = EmailAttributes.isMeshInspector(authenticationSession, attributes["link"])
        attributes[EmailAttributes.MESH_INSPECTOR] = meshInspector
        attributes.putAll(EmailAttributes.invitation(authenticationSession))
        val key = EmailAttributes.subjectKey(subjectKey, attributes["requiredActions"])
        val subject = if (meshInspector) key + EmailAttributes.MESH_INSPECTOR_SUBJECT_SUFFIX else key
        return super.processTemplate(subject, subjectAttributes, template, attributes)
    }
}
