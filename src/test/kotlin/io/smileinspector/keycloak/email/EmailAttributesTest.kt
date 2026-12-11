package io.smileinspector.keycloak.email

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.maps.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.smileinspector.keycloak.session.AuthenticationSessionNotes
import java.util.Base64
import org.keycloak.models.ClientModel
import org.keycloak.sessions.AuthenticationSessionModel

private const val LINK = "https://id.example/realms/main/login-actions/action-token?key=k&client_id="

private fun actionToken(azp: String): String {
    val encoder = Base64.getUrlEncoder().withoutPadding()
    val header = encoder.encodeToString("""{"alg":"HS512"}""".toByteArray())
    val payload = encoder.encodeToString("""{"typ":"verify-email","azp":"$azp"}""".toByteArray())
    return "$header.$payload.signature"
}

class EmailAttributesTest : StringSpec({

    fun authSession(invitationUid: String? = null, accountName: String? = null, clientId: String? = null) =
        mockk<AuthenticationSessionModel> {
            every { getAuthNote(AuthenticationSessionNotes.INVITATION_UID) } returns invitationUid
            every { getAuthNote(AuthenticationSessionNotes.ACCOUNT_NAME) } returns accountName
            every { client } returns clientId?.let { id -> mockk<ClientModel> { every { this@mockk.clientId } returns id } }
        }

    "an invited registration exposes the account it joins" {
        EmailAttributes.invitation(authSession("inv-1", " Acme Dental ")) shouldBe
            mapOf(EmailAttributes.INVITED_ACCOUNT_NAME to "Acme Dental")
    }

    "a self-registration names its own account and exposes nothing" {
        EmailAttributes.invitation(authSession(accountName = "user@example.com's account")).shouldBeEmpty()
    }

    "an invitation without an account name exposes nothing" {
        EmailAttributes.invitation(authSession("inv-1", "  ")).shouldBeEmpty()
    }

    "a mail sent outside a login exposes no invitation" {
        EmailAttributes.invitation(null).shouldBeEmpty()
    }

    "the login's client decides the brand" {
        EmailAttributes.isMeshInspector(authSession(clientId = "mi-frontend"), LINK + "smileinspector").shouldBeTrue()
        EmailAttributes.isMeshInspector(authSession(clientId = "smileinspector"), LINK + "mi-frontend").shouldBeFalse()
    }

    "without a login the link's client decides the brand" {
        EmailAttributes.isMeshInspector(null, LINK + "mi-frontend&tab_id=t").shouldBeTrue()
        EmailAttributes.isMeshInspector(null, LINK + "mi-frontend-other").shouldBeFalse()
        EmailAttributes.isMeshInspector(null, "https://id.example/realms/main/login-actions/action-token?key=k").shouldBeFalse()
        EmailAttributes.isMeshInspector(null, null).shouldBeFalse()
    }

    "a mail the admin api sent takes the brand from the action token" {
        val link = "https://id.example/realms/main/login-actions/action-token?key="
        EmailAttributes.isMeshInspector(null, link + actionToken("mi-frontend")).shouldBeTrue()
        EmailAttributes.isMeshInspector(null, link + actionToken("smileinspector")).shouldBeFalse()
        EmailAttributes.isMeshInspector(null, link + "not-a-token").shouldBeFalse()
    }

    "execute-actions with UPDATE_PASSWORD alone is titled as a password reset" {
        EmailAttributes.subjectKey("executeActionsSubject", listOf("UPDATE_PASSWORD")) shouldBe "passwordResetSubject"
        EmailAttributes.subjectKey("executeActionsSubject", listOf("UPDATE_PASSWORD", "VERIFY_EMAIL")) shouldBe
            "executeActionsSubject"
        EmailAttributes.subjectKey("emailVerificationSubject", null) shouldBe "emailVerificationSubject"
    }
})
