package io.smileinspector.keycloak.email

import org.jboss.logging.Logger
import org.keycloak.email.EmailException
import org.keycloak.email.EmailSenderProvider
import software.amazon.awssdk.services.sesv2.SesV2Client
import software.amazon.awssdk.services.sesv2.model.Body
import software.amazon.awssdk.services.sesv2.model.Content
import software.amazon.awssdk.services.sesv2.model.Destination
import software.amazon.awssdk.services.sesv2.model.EmailContent
import software.amazon.awssdk.services.sesv2.model.Message
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest

class SesEmailSenderProvider(
    private val client: SesV2Client,
) : EmailSenderProvider {

    private val logger = Logger.getLogger(SesEmailSenderProvider::class.java)

    override fun send(
        config: Map<String, String>,
        address: String,
        subject: String,
        textBody: String?,
        htmlBody: String?,
    ) {
        val from = senderOf(config)

        val body = Body.builder().apply {
            textBody?.let { text(Content.builder().charset(CHARSET).data(it).build()) }
            htmlBody?.let { html(Content.builder().charset(CHARSET).data(it).build()) }
        }.build()

        val request = SendEmailRequest.builder()
            .fromEmailAddress(from)
            .destination(Destination.builder().toAddresses(address).build())
            .content(
                EmailContent.builder()
                    .simple(
                        Message.builder()
                            .subject(Content.builder().charset(CHARSET).data(subject).build())
                            .body(body)
                            .build()
                    )
                    .build()
            )
            .build()

        try {
            val response = client.sendEmail(request)
            logger.debugf("Sent %s to %s as %s", subject, address, response.messageId())
        } catch (e: Exception) {
            throw EmailException("SES rejected the message to $address", e)
        }
    }

    override fun validate(config: Map<String, String>) {
        senderOf(config)
    }

    private fun senderOf(config: Map<String, String>): String {
        val from = config["from"]?.takeIf { it.isNotBlank() }
            ?: throw EmailException("The realm has no smtpServer.from, which is the SES sender identity")
        val displayName = config["fromDisplayName"]?.takeIf { it.isNotBlank() } ?: return from
        return "$displayName <$from>"
    }

    override fun close() = Unit

    private companion object {
        const val CHARSET = "UTF-8"
    }
}
