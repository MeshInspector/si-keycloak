package io.smileinspector.keycloak.email

import org.keycloak.Config
import org.keycloak.email.EmailSenderProvider
import org.keycloak.email.EmailSenderProviderFactory
import org.keycloak.models.KeycloakSession
import org.keycloak.models.KeycloakSessionFactory
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.services.sesv2.SesV2Client

class SesEmailSenderProviderFactory : EmailSenderProviderFactory {

    private val client: SesV2Client by lazy {
        SesV2Client.builder().httpClient(UrlConnectionHttpClient.create()).build()
    }

    override fun create(session: KeycloakSession): EmailSenderProvider = SesEmailSenderProvider(client)

    override fun init(config: Config.Scope) = Unit

    override fun postInit(factory: KeycloakSessionFactory) = Unit

    override fun close() = Unit

    override fun getId(): String = "ses"
}
