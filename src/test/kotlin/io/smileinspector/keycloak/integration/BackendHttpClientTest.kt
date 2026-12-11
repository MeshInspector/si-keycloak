package io.smileinspector.keycloak.integration

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.smileinspector.keycloak.config.ExtensionConfig
import io.smileinspector.keycloak.integration.backend.client.BackendClientException
import io.smileinspector.keycloak.integration.backend.client.BackendHttpClient
import io.smileinspector.keycloak.integration.backend.client.BackendServiceTokenProvider
import io.smileinspector.keycloak.integration.backend.dto.EmailExistsRequest
import io.smileinspector.keycloak.integration.backend.dto.EmailExistsResponse
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.time.Duration

class BackendHttpClientTest : StringSpec({

    fun config(baseUrl: String?, token: String? = "local-test-token") = ExtensionConfig(
        umsBaseUrl = baseUrl,
        umsApiToken = token,
        umsServiceClientId = null,
        umsServiceClientSecret = null,
        connectTimeout = Duration.ofSeconds(2),
        requestTimeout = Duration.ofSeconds(5),
    )

    fun withServer(handler: (HttpExchange) -> Unit, block: (String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange -> exchange.use { handler(it) } }
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }

    "post sends the api token as a bearer header and json content type" {
        var authorization: String? = null
        var contentType: String? = null
        var body: String? = null
        var path: String? = null

        withServer({ exchange ->
            authorization = exchange.requestHeaders.getFirst("Authorization")
            contentType = exchange.requestHeaders.getFirst("Content-Type")
            path = exchange.requestURI.path
            body = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            exchange.respond(200, """{"exists":true}""")
        }) { baseUrl ->
            val client = BackendHttpClient(config(baseUrl), BackendServiceTokenProvider(config(baseUrl)))

            client.post(
                "/v1/keycloak/users/exists-by-email",
                EmailExistsRequest(email = "a@b.c"),
                EmailExistsResponse::class.java,
            )
        }

        authorization shouldBe "Bearer local-test-token"
        contentType shouldBe "application/json"
        path shouldBe "/v1/keycloak/users/exists-by-email"
        body.shouldNotBeNull() shouldContain "\"email\":\"a@b.c\""
    }

    "post tolerates a trailing slash on the configured base url" {
        var path: String? = null

        withServer({ exchange ->
            path = exchange.requestURI.path
            exchange.respond(200, """{"exists":false}""")
        }) { baseUrl ->
            val withSlash = config("$baseUrl/")
            BackendHttpClient(withSlash, BackendServiceTokenProvider(withSlash))
                .post("/v1/keycloak/users/exists-by-email", mapOf("email" to "a@b.c"), EmailExistsResponse::class.java)
        }

        path shouldBe "/v1/keycloak/users/exists-by-email"
    }

    "post ignores properties the dto does not declare" {
        withServer({ exchange ->
            exchange.respond(200, """{"exists":true,"somethingTheApiAddedLater":42}""")
        }) { baseUrl ->
            val cfg = config(baseUrl)
            val response = BackendHttpClient(cfg, BackendServiceTokenProvider(cfg))
                .post("/v1/keycloak/users/exists-by-email", mapOf("email" to "a@b.c"), EmailExistsResponse::class.java)

            response.exists shouldBe true
        }
    }

    "get appends and url-encodes the query string" {
        var query: String? = null

        withServer({ exchange ->
            query = exchange.requestURI.rawQuery
            exchange.respond(200, """{"exists":false}""")
        }) { baseUrl ->
            val cfg = config(baseUrl)
            BackendHttpClient(cfg, BackendServiceTokenProvider(cfg))
                .get("/v1/keycloak/users", mapOf("email" to "a b@c.d"), EmailExistsResponse::class.java)
        }

        query shouldBe "email=a+b%40c.d"
    }

    "a non-2xx response becomes a BackendClientException carrying the status and the body" {
        withServer({ exchange ->
            exchange.respond(404, """{"message":"no such invitation"}""")
        }) { baseUrl ->
            val cfg = config(baseUrl)

            val thrown = shouldThrow<BackendClientException> {
                BackendHttpClient(cfg, BackendServiceTokenProvider(cfg))
                    .post(
                        "/v1/keycloak/users/exists-by-email",
                        EmailExistsRequest(email = "a@b.c"),
                        EmailExistsResponse::class.java,
                    )
            }

            thrown.statusCode shouldBe 404
            thrown.responseBody shouldContain "no such invitation"
            thrown.message.shouldNotBeNull() shouldContain "/v1/keycloak/users/exists-by-email"
        }
    }

    "a full account is recognised by the error code and the limit UMS sends back" {
        withServer({ exchange ->
            exchange.respond(
                409,
                """{"status":409,"code":"LIMIT_EXCEEDED","limit":"maxUsersPerAccount","max":50,"current":50,""" +
                    """"message":"Limit maxUsersPerAccount of 50 reached"}""",
            )
        }) { baseUrl ->
            val cfg = config(baseUrl)

            val thrown = shouldThrow<BackendClientException> {
                BackendHttpClient(cfg, BackendServiceTokenProvider(cfg))
                    .post("/v1/users/actions/register", emptyMap<String, String>(), EmailExistsResponse::class.java)
            }

            thrown.errorCode shouldBe "LIMIT_EXCEEDED"
            thrown.limit shouldBe "maxUsersPerAccount"
            thrown.isUsersLimitReached() shouldBe true
        }
    }

    "another limit or a 409 without a code is not taken for a full account" {
        listOf(
            """{"code":"LIMIT_EXCEEDED","limit":"maxSubAccounts"}""",
            """{"message":"User already exists"}""",
            "<html>conflict</html>",
        ).forEach { body ->
            withServer({ exchange -> exchange.respond(409, body) }) { baseUrl ->
                val cfg = config(baseUrl)

                val thrown = shouldThrow<BackendClientException> {
                    BackendHttpClient(cfg, BackendServiceTokenProvider(cfg))
                        .post("/v1/users/actions/register", emptyMap<String, String>(), EmailExistsResponse::class.java)
                }

                thrown.isUsersLimitReached() shouldBe false
            }
        }
    }

    "a body that is not the expected json becomes a BackendClientException rather than a jackson error" {
        withServer({ exchange ->
            exchange.respond(200, "<html>a proxy answered instead</html>")
        }) { baseUrl ->
            val cfg = config(baseUrl)

            val thrown = shouldThrow<BackendClientException> {
                BackendHttpClient(cfg, BackendServiceTokenProvider(cfg))
                    .post("/v1/keycloak/registrations", emptyMap<String, String>(), EmailExistsResponse::class.java)
            }

            thrown.message.shouldNotBeNull() shouldContain "could not be parsed"
            thrown.statusCode shouldBe null
        }
    }

    "an unreachable ums api becomes a BackendClientException rather than an IOException" {
        val unusedPort = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            .let { it.address.port.also { _ -> it.stop(0) } }
        val cfg = config("http://127.0.0.1:$unusedPort")

        val thrown = shouldThrow<BackendClientException> {
            BackendHttpClient(cfg, BackendServiceTokenProvider(cfg))
                .post("/v1/keycloak/registrations", emptyMap<String, String>(), EmailExistsResponse::class.java)
        }

        thrown.message.shouldNotBeNull() shouldContain "failed"
    }

    "a missing base url fails loudly and names the variable to set" {
        val cfg = config(baseUrl = null)

        val thrown = shouldThrow<IllegalArgumentException> {
            BackendHttpClient(cfg, BackendServiceTokenProvider(cfg))
                .post("/v1/keycloak/registrations", emptyMap<String, String>(), EmailExistsResponse::class.java)
        }

        thrown.message.shouldNotBeNull() shouldContain ExtensionConfig.ENV_UMS_BASE_URL
    }

    "a missing api token fails loudly and names the variable to set" {
        val cfg = config(baseUrl = "http://127.0.0.1:1", token = null)

        val thrown = shouldThrow<IllegalArgumentException> {
            BackendHttpClient(cfg, BackendServiceTokenProvider(cfg))
                .post("/v1/keycloak/registrations", emptyMap<String, String>(), EmailExistsResponse::class.java)
        }

        thrown.message.shouldNotBeNull() shouldContain ExtensionConfig.ENV_UMS_API_TOKEN
    }
})

private fun HttpExchange.respond(status: Int, body: String) {
    val bytes = body.toByteArray(StandardCharsets.UTF_8)
    responseHeaders.add("Content-Type", "application/json")
    sendResponseHeaders(status, bytes.size.toLong())
    responseBody.write(bytes)
}

private inline fun <T> HttpExchange.use(block: (HttpExchange) -> T): T =
    try {
        block(this)
    } finally {
        close()
    }
