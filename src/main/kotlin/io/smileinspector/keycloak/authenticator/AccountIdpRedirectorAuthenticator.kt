package io.smileinspector.keycloak.authenticator

import io.smileinspector.keycloak.idp.ExternalIdp
import jakarta.ws.rs.core.Response
import org.jboss.logging.Logger
import org.keycloak.authentication.AuthenticationFlowContext
import org.keycloak.authentication.AuthenticationFlowError
import org.keycloak.authentication.authenticators.browser.IdentityProviderAuthenticator

class AccountIdpRedirectorAuthenticator : IdentityProviderAuthenticator() {

    private val logger = Logger.getLogger(AccountIdpRedirectorAuthenticator::class.java)

    override fun authenticate(context: AuthenticationFlowContext) {
        val client = context.authenticationSession.client
        val alias = ExternalIdp.aliasFor(client)
        if (alias == null) {
            logger.errorf("Client %s runs the embed browser flow but has no %s attribute", client?.clientId, ExternalIdp.CLIENT_ATTRIBUTE)
            fail(context, AuthenticationFlowError.IDENTITY_PROVIDER_NOT_FOUND, Response.Status.INTERNAL_SERVER_ERROR, "siEmbedIdpUnavailable")
            return
        }

        context.forwardedErrorMessage?.let { forwarded ->
            fail(context, AuthenticationFlowError.IDENTITY_PROVIDER_ERROR, Response.Status.BAD_GATEWAY, forwarded.message, *(forwarded.parameters ?: emptyArray()))
            return
        }

        val idp = context.session.identityProviders().getByAlias(alias)
        if (idp == null || !idp.isEnabled) {
            logger.errorf("Client %s points at identity provider %s, which is missing or disabled", client.clientId, alias)
            fail(context, AuthenticationFlowError.IDENTITY_PROVIDER_DISABLED, Response.Status.INTERNAL_SERVER_ERROR, "siEmbedIdpUnavailable")
            return
        }

        redirect(context, alias)
    }

    private fun fail(
        context: AuthenticationFlowContext,
        error: AuthenticationFlowError,
        status: Response.Status,
        message: String,
        vararg params: Any?,
    ) {
        context.failure(error, context.form().setError(message, *params).createErrorPage(status))
    }
}
