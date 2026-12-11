package io.smileinspector.keycloak.integration

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.smileinspector.keycloak.integration.backend.BackendApiProviderImpl
import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import io.smileinspector.keycloak.integration.backend.client.BackendHttpClient
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationRequest
import io.smileinspector.keycloak.integration.backend.dto.CompleteRegistrationResponse
import io.smileinspector.keycloak.integration.backend.dto.EmailExistsRequest
import io.smileinspector.keycloak.integration.backend.dto.EmailExistsResponse
import io.smileinspector.keycloak.integration.backend.dto.LookupByEmailRequest
import io.smileinspector.keycloak.integration.backend.dto.LookupByEmailResponse
import io.smileinspector.keycloak.integration.backend.dto.InvitationListResponse
import io.smileinspector.keycloak.integration.backend.dto.InvitationResponse
import org.keycloak.models.KeycloakSession

class BackendApiProviderImplTest : StringSpec({

    fun provider(client: BackendHttpClient) = BackendApiProviderImpl(mockk<KeycloakSession>(), client)

    "findPendingInvitation queries AMS by email and status and unwraps the first item" {
        val client = mockk<BackendHttpClient>()
        val path = slot<String>()
        val query = slot<Map<String, String>>()
        val invitation = InvitationResponse(uid = "inv-1", accountUid = "acc-1", email = "a@b.c", status = "PENDING")
        every {
            client.get(capture(path), capture(query), InvitationListResponse::class.java)
        } returns InvitationListResponse(items = listOf(invitation))

        provider(client).findPendingInvitation("acc-1", "a@b.c") shouldBe invitation

        path.captured shouldBe "/v1/invitations"
        query.captured shouldBe mapOf("accountUid" to "acc-1", "email" to "a@b.c", "status" to "PENDING")
    }

    "findPendingInvitation returns null when AMS knows of no invitation for the address" {
        val client = mockk<BackendHttpClient>()
        every {
            client.get(any(), any(), InvitationListResponse::class.java)
        } returns InvitationListResponse(items = emptyList())

        provider(client).findPendingInvitation("acc-1", "a@b.c") shouldBe null
    }

    "findPendingInvitation ignores an item whose status is not PENDING, whatever the filter asked for" {
        val client = mockk<BackendHttpClient>()
        every {
            client.get(any(), any(), InvitationListResponse::class.java)
        } returns InvitationListResponse(items = listOf(InvitationResponse(uid = "inv-1", accountUid = "acc-1", status = "EXPIRED")))

        provider(client).findPendingInvitation("acc-1", "a@b.c") shouldBe null
    }

    "findPendingInvitation ignores an item with no uid, which nothing could accept" {
        val client = mockk<BackendHttpClient>()
        every {
            client.get(any(), any(), InvitationListResponse::class.java)
        } returns InvitationListResponse(items = listOf(InvitationResponse(uid = null, accountUid = "acc-1", status = "PENDING")))

        provider(client).findPendingInvitation("acc-1", "a@b.c") shouldBe null
    }

    "findPendingInvitation ignores an invitation for a different account than the one asked about" {
        val client = mockk<BackendHttpClient>()
        every {
            client.get(any(), any(), InvitationListResponse::class.java)
        } returns InvitationListResponse(
            items = listOf(InvitationResponse(uid = "inv-1", accountUid = "someone-elses", status = "PENDING")),
        )

        provider(client).findPendingInvitation("acc-1", "a@b.c") shouldBe null
    }

    "acceptInvitation posts to the accept endpoint for that invitation" {
        val client = mockk<BackendHttpClient>()
        val path = slot<String>()
        every {
            client.post(capture(path), any(), InvitationResponse::class.java)
        } returns InvitationResponse(uid = "inv-1", status = "ACCEPTED")

        provider(client).acceptInvitation("inv-1")

        path.captured shouldBe "/v1/invitations/inv-1/accept"
    }

    "completeRegistration posts the request to the registrations endpoint and returns the response" {
        val client = mockk<BackendHttpClient>()
        val path = slot<String>()
        val body = slot<Any>()
        val expected = CompleteRegistrationResponse(uid = "user-1", accountUid = "acc-1")
        every {
            client.post(capture(path), capture(body), CompleteRegistrationResponse::class.java)
        } returns expected

        val request = CompleteRegistrationRequest(uid = "kc-1", email = "a@b.c", username = "a@b.c")
        provider(client).completeRegistration(request) shouldBe expected

        path.captured shouldBe "/v1/users/actions/register"
        body.captured shouldBe request
    }

    "emailExists wraps the address in a request body and unwraps the boolean out of the response" {
        val client = mockk<BackendHttpClient>()
        val path = slot<String>()
        val body = slot<Any>()
        every {
            client.post(capture(path), capture(body), EmailExistsResponse::class.java)
        } returns EmailExistsResponse(exists = true)

        provider(client).emailExists("a@b.c") shouldBe true

        path.captured shouldBe "/v1/keycloak/users/exists-by-email"
        body.captured shouldBe EmailExistsRequest("a@b.c")
    }

    "emailExists returns false when the ums api says the address is free" {
        val client = mockk<BackendHttpClient>()
        every { client.post(any(), any(), EmailExistsResponse::class.java) } returns EmailExistsResponse(exists = false)

        provider(client).emailExists("a@b.c") shouldBe false
    }

    "a transport failure propagates as BackendClientException rather than being swallowed" {
        val client = mockk<BackendHttpClient>()
        every {
            client.get(any(), any(), InvitationListResponse::class.java)
        } throws BackendClientException("Call to /v1/invitations returned 503", statusCode = 503)

        val thrown = shouldThrow<BackendClientException> {
            provider(client).findPendingInvitation("acc-1", "a@b.c")
        }

        thrown.statusCode shouldBe 503
    }

    "lookupByEmail posts the address to the lookup endpoint and returns the user" {
        val client = mockk<BackendHttpClient>()
        val path = slot<String>()
        val body = slot<Any>()
        val expected = LookupByEmailResponse(
            uid = "11111111-1111-1111-1111-111111111111",
            email = "migrating@example.com",
            firstName = "Mig",
            lastName = "Rating",
            disabled = false,
        )
        every {
            client.post(capture(path), capture(body), LookupByEmailResponse::class.java)
        } returns expected

        provider(client).lookupByEmail("migrating@example.com") shouldBe expected

        path.captured shouldBe "/v1/keycloak/users/lookup-by-email"
        body.captured shouldBe LookupByEmailRequest("migrating@example.com")
    }

    "lookupByEmail returns null when the ums api does not know the address" {
        val client = mockk<BackendHttpClient>()
        every {
            client.post(any(), any(), LookupByEmailResponse::class.java)
        } throws BackendClientException("not found", statusCode = 404)

        provider(client).lookupByEmail("stranger@example.com") shouldBe null
    }

    "lookupByEmail rethrows anything that is not a 404 so a blip cannot look like a deleted account" {
        val client = mockk<BackendHttpClient>()
        every {
            client.post(any(), any(), LookupByEmailResponse::class.java)
        } throws BackendClientException("gateway", statusCode = 502)

        val thrown = shouldThrow<BackendClientException> {
            provider(client).lookupByEmail("migrating@example.com")
        }

        thrown.statusCode shouldBe 502
    }

    "lookupByEmail rethrows a transport failure, which carries no status at all" {
        val client = mockk<BackendHttpClient>()
        every {
            client.post(any(), any(), LookupByEmailResponse::class.java)
        } throws BackendClientException("Call to /v1/keycloak/users/lookup-by-email failed")

        shouldThrow<BackendClientException> { provider(client).lookupByEmail("migrating@example.com") }
    }
})
