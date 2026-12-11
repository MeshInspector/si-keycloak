package io.smileinspector.keycloak.storage

import io.smileinspector.keycloak.integration.auth.AuthApiClient
import io.smileinspector.keycloak.integration.auth.dto.AuthLoginRequest
import io.smileinspector.keycloak.integration.backend.BackendApiProvider
import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import io.smileinspector.keycloak.integration.backend.dto.LookupByEmailResponse
import io.smileinspector.keycloak.user.UserAttributes
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import org.jboss.logging.Logger
import org.keycloak.component.ComponentModel
import org.keycloak.credential.CredentialInput
import org.keycloak.credential.CredentialInputValidator
import org.keycloak.models.KeycloakSession
import org.keycloak.models.RealmModel
import org.keycloak.models.UserCredentialModel
import org.keycloak.models.UserModel
import org.keycloak.models.UserProvider
import org.keycloak.models.credential.PasswordCredentialModel
import org.keycloak.storage.UserStoragePrivateUtil
import org.keycloak.storage.UserStorageProvider
import org.keycloak.storage.user.UserLookupProvider
import org.keycloak.storage.user.UserRegistrationProvider

class CognitoFederationProvider(
    private val session: KeycloakSession,
    private val model: ComponentModel,
    private val authApiClient: AuthApiClient,
    private val clock: Clock = Clock.systemUTC(),
    private val localStorage: (KeycloakSession) -> UserProvider = UserStoragePrivateUtil::userLocalStorage,
) : UserStorageProvider, UserLookupProvider, UserRegistrationProvider, CredentialInputValidator {

    private val logger = Logger.getLogger(CognitoFederationProvider::class.java)

    override fun getUserById(realm: RealmModel, id: String): UserModel? = null

    override fun getUserByUsername(realm: RealmModel, username: String): UserModel? =
        getUserByEmail(realm, username)

    override fun getUserByEmail(realm: RealmModel, email: String): UserModel? {
        val found = session.getProvider(BackendApiProvider::class.java).lookupByEmail(email)
            ?: return null

        val uid = found.uid
        if (uid.isNullOrBlank()) {
            logger.warnf("The ums api returned no uid for %s; refusing to import under a generated id", email)
            return null
        }

        val local = localStorage(session)
        local.getUserById(realm, uid)?.let { return it }

        return importUser(local, realm, uid, email, found)
    }

    // Returning null declines, so Keycloak falls through to local storage; nothing is created in Cognito.
    override fun addUser(realm: RealmModel, username: String): UserModel? = null

    // Keycloak routes a delete through the storage provider for every user carrying a federationLink and
    // fails with "User couldn't be deleted" if it cannot remove. Keycloak removes the local record itself.
    override fun removeUser(realm: RealmModel, user: UserModel): Boolean = true

    override fun supportsCredentialType(credentialType: String): Boolean =
        credentialType == PasswordCredentialModel.TYPE

    override fun isConfiguredFor(realm: RealmModel, user: UserModel, credentialType: String): Boolean =
        supportsCredentialType(credentialType)

    override fun isValid(realm: RealmModel, user: UserModel, input: CredentialInput): Boolean {
        if (!supportsCredentialType(input.type)) return false

        val email = user.email
        val password = input.challengeResponse
        if (email.isNullOrBlank() || password.isNullOrEmpty()) return false

        if (!validateAgainstAuthApi(user, email, password)) return false

        migrate(user, password)
        return true
    }

    override fun close() = Unit

    private fun importUser(
        local: UserProvider,
        realm: RealmModel,
        uid: String,
        email: String,
        found: LookupByEmailResponse,
    ): UserModel {
        val imported = local.addUser(realm, uid, found.email ?: email, true, false)

        imported.email = found.email ?: email
        imported.firstName = found.firstName
        imported.lastName = found.lastName
        imported.isEmailVerified = true
        imported.isEnabled = !found.disabled
        imported.federationLink = model.id
        imported.setSingleAttribute(UserAttributes.COGNITO_SUB, uid)

        logger.infof("Imported %s from the ums api as keycloak user %s", imported.email, uid)
        return imported
    }

    private fun validateAgainstAuthApi(user: UserModel, email: String, password: String): Boolean =
        try {
            authApiClient.login(AuthLoginRequest(login = email, password = password))
            true
        } catch (e: BackendClientException) {
            if (e.statusCode == 401) {
                logger.debugf("The auth api rejected the credentials of %s", user.id)
            } else {
                logger.warnf(
                    e,
                    "The auth api could not validate the credentials of %s; treating them as invalid",
                    user.id,
                )
            }
            false
        }

    private fun migrate(user: UserModel, password: String) {
        try {
            user.credentialManager().updateCredential(UserCredentialModel.password(password))
        } catch (e: Exception) {
            logger.errorf(
                e,
                "Could not store the local password for %s; letting the login through and retrying the " +
                    "import on the next one",
                user.id,
            )
            return
        }

        user.setSingleAttribute(UserAttributes.MIGRATED_FROM_COGNITO_AT, now())
        user.federationLink = null
        logger.infof("Migrated %s off cognito", user.id)
    }

    private fun now(): String =
        DateTimeFormatter.ISO_INSTANT.format(Instant.now(clock).truncatedTo(ChronoUnit.SECONDS))
}
