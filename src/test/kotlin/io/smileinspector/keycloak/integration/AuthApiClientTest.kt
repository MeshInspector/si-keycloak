package io.smileinspector.keycloak.integration

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.smileinspector.keycloak.config.ExtensionConfig
import io.smileinspector.keycloak.integration.auth.AuthApiClient
import io.smileinspector.keycloak.integration.auth.dto.AuthLoginRequest
import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.time.Duration

class AuthApiClientTest : StringSpec({

    fun config(baseUrl: String?) = ExtensionConfig(
        umsBaseUrl = "https://ums.example.invalid",
        umsApiToken = "must-not-be-sent",
        umsServiceClientId = null,
        umsServiceClientSecret = null,
        connectTimeout = Duration.ofSeconds(2),
        requestTimeout = Duration.ofSeconds(5),
        authApiBaseUrl = baseUrl,
        authConnectTimeout = Duration.ofSeconds(2),
        authRequestTimeout = Duration.ofSeconds(5),
    )

    fun withServer(handler: (HttpExchange) -> Unit, block: (String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            try {
                handler(exchange)
            } finally {
                exchange.close()
            }
        }
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }

    "a 200 posts login and password to /v1/auth/login and returns the tokens" {
        var path: String? = null
        var contentType: String? = null
        var body: String? = null

        withServer({ exchange ->
            path = exchange.requestURI.path
            contentType = exchange.requestHeaders.getFirst("Content-Type")
            body = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            exchange.respond(200, """{"accessToken":"at","refreshToken":"rt","expiresIn":3600}""")
        }) { baseUrl ->
            val response = AuthApiClient(config(baseUrl))
                .login(AuthLoginRequest(login = "user@example.com", password = "sup3rS3cret!"))

            response.accessToken shouldBe "at"
            response.refreshToken shouldBe "rt"
            response.expiresIn shouldBe 3600L
        }

        path shouldBe "/v1/auth/login"
        contentType shouldBe "application/json"
        body.shouldNotBeNull() shouldContain "\"login\":\"user@example.com\""
    }

    "the auth api is asked to check the password against cognito only" {
        var provider: String? = null

        withServer({ exchange ->
            provider = exchange.requestHeaders.getFirst("X-SI-Auth-Provider")
            exchange.respond(200, """{"accessToken":"at"}""")
        }) { baseUrl ->
            AuthApiClient(config(baseUrl)).login(AuthLoginRequest(login = "a@b.c", password = "p"))
        }

        provider shouldBe "cognito"
    }

    "the ums api token is never sent to the auth api" {
        var authorization: String? = "not-read-yet"

        withServer({ exchange ->
            authorization = exchange.requestHeaders.getFirst("Authorization")
            exchange.respond(200, """{"accessToken":"at","refreshToken":"rt","expiresIn":1}""")
        }) { baseUrl ->
            AuthApiClient(config(baseUrl)).login(AuthLoginRequest(login = "a@b.c", password = "p"))
        }

        authorization.shouldBeNull()
    }

    "a trailing slash on the base url does not double up in the path" {
        var path: String? = null

        withServer({ exchange ->
            path = exchange.requestURI.path
            exchange.respond(200, """{"accessToken":"at"}""")
        }) { baseUrl ->
            AuthApiClient(config("$baseUrl/")).login(AuthLoginRequest(login = "a@b.c", password = "p"))
        }

        path shouldBe "/v1/auth/login"
    }

    "a 401 becomes a BackendClientException carrying the status" {
        withServer({ exchange -> exchange.respond(401, """{"message":"Unauthorized"}""") }) { baseUrl ->
            val thrown = shouldThrow<BackendClientException> {
                AuthApiClient(config(baseUrl)).login(AuthLoginRequest(login = "a@b.c", password = "wrong"))
            }

            thrown.statusCode shouldBe 401
        }
    }

    "a 502 becomes a BackendClientException carrying the status" {
        withServer({ exchange -> exchange.respond(502, """{"message":"upstream"}""") }) { baseUrl ->
            val thrown = shouldThrow<BackendClientException> {
                AuthApiClient(config(baseUrl)).login(AuthLoginRequest(login = "a@b.c", password = "p"))
            }

            thrown.statusCode shouldBe 502
        }
    }

    "a body that is not the expected json becomes a BackendClientException rather than a jackson error" {
        withServer({ exchange -> exchange.respond(200, "<html>a proxy answered instead</html>") }) { baseUrl ->
            val thrown = shouldThrow<BackendClientException> {
                AuthApiClient(config(baseUrl)).login(AuthLoginRequest(login = "a@b.c", password = "p"))
            }

            thrown.message.shouldNotBeNull() shouldContain "could not be parsed"
            thrown.statusCode shouldBe null
        }
    }

    "an unreachable auth api becomes a BackendClientException rather than an IOException" {
        val unusedPort = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            .let { it.address.port.also { _ -> it.stop(0) } }

        val thrown = shouldThrow<BackendClientException> {
            AuthApiClient(config("http://127.0.0.1:$unusedPort"))
                .login(AuthLoginRequest(login = "a@b.c", password = "p"))
        }

        thrown.message.shouldNotBeNull() shouldContain "failed"
    }

    "no failure message ever contains the password" {
        withServer({ exchange -> exchange.respond(401, """{"message":"Unauthorized"}""") }) { baseUrl ->
            val thrown = shouldThrow<BackendClientException> {
                AuthApiClient(config(baseUrl))
                    .login(AuthLoginRequest(login = "a@b.c", password = "the-secret-password"))
            }

            thrown.responseBody.shouldNotBeNull() shouldContain "Unauthorized"
            thrown.message.shouldNotBeNull() shouldNotContain "the-secret-password"
            thrown.responseBody.shouldNotBeNull() shouldNotContain "the-secret-password"
        }
    }

    "a missing base url fails loudly and names the variable to set" {
        val thrown = shouldThrow<IllegalArgumentException> {
            AuthApiClient(config(null)).login(AuthLoginRequest(login = "a@b.c", password = "p"))
        }

        thrown.message.shouldNotBeNull() shouldContain ExtensionConfig.ENV_AUTH_API_BASE_URL
    }
})

private fun HttpExchange.respond(status: Int, body: String) {
    val bytes = body.toByteArray(StandardCharsets.UTF_8)
    responseHeaders.add("Content-Type", "application/json")
    sendResponseHeaders(status, bytes.size.toLong())
    responseBody.write(bytes)
}
