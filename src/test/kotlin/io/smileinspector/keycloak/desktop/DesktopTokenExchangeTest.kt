package io.smileinspector.keycloak.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.smileinspector.keycloak.config.ExtensionConfig
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.Base64

class DesktopTokenExchangeTest : StringSpec({

    fun config() = ExtensionConfig(
        umsBaseUrl = null,
        umsApiToken = null,
        umsServiceClientId = null,
        umsServiceClientSecret = null,
        connectTimeout = Duration.ofSeconds(2),
        requestTimeout = Duration.ofSeconds(5),
    )

    fun idToken(payload: String): String {
        val part = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payload.toByteArray(StandardCharsets.UTF_8))
        return "header.$part.signature"
    }

    fun withServer(handler: (HttpExchange) -> Unit, block: (String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange -> exchange.use { handler(it) } }
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}/token")
        } finally {
            server.stop(0)
        }
    }

    "emailFromIdToken reads the email claim" {
        DesktopTokenExchange.emailFromIdToken(idToken("""{"email":"user@example.com","sub":"1"}""")) shouldBe
            "user@example.com"
    }

    "emailFromIdToken returns null when the claim or the token is unusable" {
        DesktopTokenExchange.emailFromIdToken(idToken("""{"sub":"1"}""")) shouldBe null
        DesktopTokenExchange.emailFromIdToken("not-a-jwt") shouldBe null
    }

    "exchange posts the authorization code grant and returns the refresh token and email" {
        var body = ""
        var contentType = ""

        withServer({ exchange ->
            body = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            contentType = exchange.requestHeaders.getFirst("Content-Type") ?: ""
            val token = idToken("""{"email":"a@b.io"}""")
            val response = """{"access_token":"at","refresh_token":"rt","id_token":"$token"}"""
                .toByteArray(StandardCharsets.UTF_8)
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.write(response)
        }) { url ->
            val tokens = DesktopTokenExchange(config()).exchange(
                tokenUrl = url,
                clientId = "si-desktop",
                code = "the code",
                redirectUri = "https://id.example.io/realms/main/desktop-auth/callback",
                codeVerifier = "the-verifier",
            )

            tokens.refreshToken shouldBe "rt"
            tokens.email shouldBe "a@b.io"
        }

        contentType shouldBe "application/x-www-form-urlencoded"
        body shouldContain "grant_type=authorization_code"
        body shouldContain "client_id=si-desktop"
        body shouldContain "code=the+code"
        body shouldContain "code_verifier=the-verifier"
        body shouldContain "redirect_uri=https%3A%2F%2Fid.example.io%2Frealms%2Fmain%2Fdesktop-auth%2Fcallback"
    }

    "exchange fails loudly when keycloak rejects the code" {
        withServer({ exchange ->
            val response = """{"error":"invalid_grant"}""".toByteArray(StandardCharsets.UTF_8)
            exchange.sendResponseHeaders(400, response.size.toLong())
            exchange.responseBody.write(response)
        }) { url ->
            val thrown = shouldThrow<DesktopTokenExchangeException> {
                DesktopTokenExchange(config()).exchange(url, "si-desktop", "c", "https://x/cb", "v")
            }

            thrown.message shouldContain "invalid_grant"
        }
    }

    "exchange fails when the response carries no refresh token" {
        withServer({ exchange ->
            val response = """{"access_token":"at"}""".toByteArray(StandardCharsets.UTF_8)
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.write(response)
        }) { url ->
            shouldThrow<DesktopTokenExchangeException> {
                DesktopTokenExchange(config()).exchange(url, "si-desktop", "c", "https://x/cb", "v")
            }
        }
    }
})
