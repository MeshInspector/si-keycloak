package io.smileinspector.keycloak.email

import com.fasterxml.jackson.databind.ObjectMapper
import io.smileinspector.keycloak.session.AuthenticationSessionNotes
import java.net.URI
import java.util.Base64
import org.keycloak.sessions.AuthenticationSessionModel

object EmailAttributes {

    const val INVITED_ACCOUNT_NAME = "siInvitedAccountName"
    const val MESH_INSPECTOR = "siMeshInspector"
    const val MESH_INSPECTOR_SUBJECT_SUFFIX = "MeshInspector"

    private const val MESH_INSPECTOR_CLIENT_ID = "mi-frontend"
    private const val CLIENT_ID_PARAM = "client_id"
    private const val ACTION_TOKEN_PARAM = "key"
    private const val ISSUED_FOR_CLAIM = "azp"
    private const val UPDATE_PASSWORD = "UPDATE_PASSWORD"
    private const val PASSWORD_RESET_SUBJECT = "passwordResetSubject"

    private val objectMapper = ObjectMapper()

    fun invitation(authSession: AuthenticationSessionModel?): Map<String, String> {
        authSession ?: return emptyMap()
        if (authSession.getAuthNote(AuthenticationSessionNotes.INVITATION_UID).isNullOrBlank()) return emptyMap()
        val accountName = authSession.getAuthNote(AuthenticationSessionNotes.ACCOUNT_NAME)?.trim()
        if (accountName.isNullOrEmpty()) return emptyMap()
        return mapOf(INVITED_ACCOUNT_NAME to accountName)
    }

    // A mail sent by the admin api carries its client only as the azp of the action token in the link.
    fun isMeshInspector(authSession: AuthenticationSessionModel?, link: Any?): Boolean {
        val clientId = authSession?.client?.clientId ?: (link as? String)?.let(::clientIdOf)
        return clientId == MESH_INSPECTOR_CLIENT_ID
    }

    // This is how the auth api resets a password.
    fun subjectKey(subjectKey: String, requiredActions: Any?): String =
        if ((requiredActions as? List<*>) == listOf(UPDATE_PASSWORD)) PASSWORD_RESET_SUBJECT else subjectKey

    private fun clientIdOf(link: String): String? {
        val params = queryParams(link)
        return params[CLIENT_ID_PARAM] ?: params[ACTION_TOKEN_PARAM]?.let(::issuedFor)
    }

    private fun queryParams(link: String): Map<String, String> =
        runCatching { URI.create(link).rawQuery }.getOrNull()
            ?.split('&')
            ?.associate { it.substringBefore('=') to it.substringAfter('=', "") }
            .orEmpty()

    private fun issuedFor(actionToken: String): String? = runCatching {
        val payload = Base64.getUrlDecoder().decode(actionToken.split('.')[1])
        objectMapper.readTree(payload).path(ISSUED_FOR_CLAIM).textValue()
    }.getOrNull()
}
