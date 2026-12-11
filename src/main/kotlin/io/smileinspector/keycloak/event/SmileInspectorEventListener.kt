package io.smileinspector.keycloak.event

import io.smileinspector.keycloak.integration.backend.BackendApiProvider
import io.smileinspector.keycloak.user.UserAttributes
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import org.jboss.logging.Logger
import org.keycloak.events.Event
import org.keycloak.events.EventListenerProvider
import org.keycloak.events.EventType
import org.keycloak.events.admin.AdminEvent
import org.keycloak.events.admin.OperationType
import org.keycloak.events.admin.ResourceType
import org.keycloak.models.KeycloakSession
import org.keycloak.models.UserModel

class SmileInspectorEventListener(
    private val session: KeycloakSession,
    private val clock: Clock = Clock.systemUTC(),
) : EventListenerProvider {

    private val logger = Logger.getLogger(SmileInspectorEventListener::class.java)

    override fun onEvent(event: Event) {
        when (event.type) {
            EventType.LOGIN -> runCatching { recordLogin(event) }
                .onFailure { logger.warnf(it, "Failed to record the login of %s", event.userId) }

            EventType.REGISTER -> runCatching { crossCheckWithUms(event) }
                .onFailure { logger.debugf(it, "REGISTER cross-check failed for %s", event.userId) }

            else -> Unit
        }
    }

    override fun onEvent(event: AdminEvent, includeRepresentation: Boolean) {
        if (event.resourceType != ResourceType.USER || event.operationType != OperationType.CREATE) return
        logger.warnf(
            "Keycloak user created through the Admin API (%s). The registration flow was bypassed, so no " +
                "users row was written and this account will get 401 from /v1/** until it is linked.",
            event.resourcePath,
        )
    }

    override fun close() = Unit

    private fun recordLogin(event: Event) {
        val user = userOf(event) ?: return
        val now = DateTimeFormatter.ISO_INSTANT.format(Instant.now(clock).truncatedTo(ChronoUnit.SECONDS))

        if (user.getFirstAttribute(UserAttributes.LAST_LOGIN_AT) == null) {
            user.setSingleAttribute(UserAttributes.FIRST_LOGIN_AT, now)
        }
        user.setSingleAttribute(UserAttributes.LAST_LOGIN_AT, now)

        event.clientId?.takeIf { it.isNotBlank() }
            ?.let { user.setSingleAttribute(UserAttributes.LAST_LOGIN_CLIENT_ID, it) }
    }

    private fun crossCheckWithUms(event: Event) {
        val user = userOf(event)
        val address = event.details?.get("email") ?: user?.email
        if (address.isNullOrBlank()) {
            logger.warnf("REGISTER for %s carried no email; cannot cross-check against UMS", event.userId)
            return
        }

        val linked = session.getProvider(BackendApiProvider::class.java).emailExists(address)
        user?.setSingleAttribute(UserAttributes.UMS_LINKED, linked.toString())
        if (!linked) {
            logger.errorf(
                "Keycloak user %s (%s) registered but has no UMS user. si-ums-registration is missing from " +
                    "the registration flow, or it ran before registration-user-creation.",
                event.userId,
                address,
            )
        }
    }

    private fun userOf(event: Event): UserModel? {
        val realm = event.realmId?.let { session.realms().getRealm(it) } ?: return null
        return event.userId?.let { session.users().getUserById(realm, it) }
    }
}
