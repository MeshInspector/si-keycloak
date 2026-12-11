package io.smileinspector.keycloak.idp

import org.keycloak.authentication.authenticators.broker.AbstractIdpAuthenticator
import org.keycloak.authentication.authenticators.broker.util.SerializedBrokeredIdentityContext
import org.keycloak.models.ClientModel
import org.keycloak.models.KeycloakSession
import org.keycloak.sessions.AuthenticationSessionModel

object ExternalIdp {
    const val CLIENT_ATTRIBUTE = "si.external.idp"
    const val ACCOUNT_UID_CONFIG = "si.accountUid"

    fun aliasFor(client: ClientModel?): String? = client?.getAttribute(CLIENT_ATTRIBUTE)?.takeIf { it.isNotBlank() }

    fun accountUidOfBrokeringIdp(session: KeycloakSession, authSession: AuthenticationSessionModel): String? {
        val alias = SerializedBrokeredIdentityContext
            .readFromAuthenticationSession(authSession, AbstractIdpAuthenticator.BROKERED_CONTEXT_NOTE)
            ?.identityProviderId
            ?: return null
        return session.identityProviders().getByAlias(alias)
            ?.config
            ?.get(ACCOUNT_UID_CONFIG)
            ?.takeIf { it.isNotBlank() }
    }
}
