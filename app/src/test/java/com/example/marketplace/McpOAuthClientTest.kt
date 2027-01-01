package com.example.marketplace

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64

class McpOAuthClientTest {

    @Test
    fun discoversMetadataRegistersDynamicallyAndExchangesCodeWithPkceS256() = runTest {
        var lastTokenForm = emptyMap<String, String>()
        var registerCalled = false

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        val baseUrl = "http://127.0.0.1:$port"

        server.createContext("/mcp") { exchange ->
            exchange.responseHeaders.add(
                "WWW-Authenticate",
                """Bearer resource_metadata="$baseUrl/.well-known/oauth-protected-resource", scope="mcp:read mcp:write""""
            )
            exchange.sendResponseHeaders(401, -1)
            exchange.close()
        }
        server.createContext("/.well-known/oauth-protected-resource") { exchange ->
            val body = """
                {
                  "resource": "$baseUrl/mcp",
                  "authorization_servers": ["$baseUrl"]
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/.well-known/oauth-authorization-server") { exchange ->
            val body = """
                {
                  "issuer": "$baseUrl",
                  "authorization_endpoint": "$baseUrl/authorize",
                  "token_endpoint": "$baseUrl/token",
                  "registration_endpoint": "$baseUrl/register",
                  "code_challenge_methods_supported": ["S256"]
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/register") { exchange ->
            registerCalled = true
            val body = """{ "client_id": "dyn-client-123" }""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(201, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/token") { exchange ->
            val raw = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
            lastTokenForm = parseForm(raw)
            val body = """
                {
                  "access_token": "tok_abc_123",
                  "token_type": "bearer",
                  "expires_in": 3600
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)
            val start = client.prepareAuthorization(
                endpointUrl = "$baseUrl/mcp",
                serverName = "Test MCP"
            ).getOrThrow()

            assertTrue("Expected RFC 7591 dynamic registration to run", registerCalled)
            assertEquals("dyn-client-123", start.session.clientId)

            val authParams = parseForm(start.authorizationUrl.substringAfter('?'))
            assertEquals("code", authParams["response_type"])
            assertEquals("dyn-client-123", authParams["client_id"])
            assertEquals(MCP_OAUTH_REDIRECT_URI, authParams["redirect_uri"])
            assertEquals("S256", authParams["code_challenge_method"])
            assertEquals("mcp:read mcp:write", authParams["scope"])
            assertEquals("$baseUrl/mcp", authParams["resource"])
            assertEquals(start.session.state, authParams["state"])

            val expectedChallenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256")
                    .digest(start.session.codeVerifier.toByteArray(Charsets.US_ASCII))
            )
            assertEquals(expectedChallenge, authParams["code_challenge"])

            // CSRF protection: mismatched state must be rejected.
            val badStateResult = client.exchangeAuthorizationCode(
                start.session,
                "$MCP_OAUTH_REDIRECT_URI?code=auth-code-1&state=wrong-state"
            )
            assertTrue(badStateResult.isFailure)
            assertTrue(badStateResult.exceptionOrNull() is SecurityException)

            // Valid state exchanges authorization code + PKCE verifier.
            val token = client.exchangeAuthorizationCode(
                start.session,
                "$MCP_OAUTH_REDIRECT_URI?code=auth-code-1&state=${start.session.state}"
            ).getOrThrow()

            assertEquals("Bearer tok_abc_123", token.toAuthorizationHeaderValue())
            assertEquals("authorization_code", lastTokenForm["grant_type"])
            assertEquals("auth-code-1", lastTokenForm["code"])
            assertEquals(start.session.codeVerifier, lastTokenForm["code_verifier"])
            assertEquals(MCP_OAUTH_REDIRECT_URI, lastTokenForm["redirect_uri"])
            assertEquals("dyn-client-123", lastTokenForm["client_id"])
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun requiresCustomClientIdWhenDynamicRegistrationEndpointMissing() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        val baseUrl = "http://127.0.0.1:$port"

        server.createContext("/mcp") { exchange ->
            exchange.sendResponseHeaders(401, -1)
            exchange.close()
        }
        server.createContext("/.well-known/oauth-authorization-server") { exchange ->
            val body = """
                {
                  "issuer": "$baseUrl",
                  "authorization_endpoint": "$baseUrl/authorize",
                  "token_endpoint": "$baseUrl/token",
                  "code_challenge_methods_supported": ["S256"]
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)

            val missingClientId = client.prepareAuthorization(
                endpointUrl = "$baseUrl/mcp",
                serverName = "No DCR Server"
            )
            assertTrue(missingClientId.isFailure)
            assertTrue(missingClientId.exceptionOrNull() is McpOAuthClientIdRequiredException)

            val withCustomId = client.prepareAuthorization(
                endpointUrl = "$baseUrl/mcp",
                serverName = "No DCR Server",
                customClientId = "my-preregistered-id"
            ).getOrThrow()
            assertEquals("my-preregistered-id", withCustomId.session.clientId)
            val params = parseForm(withCustomId.authorizationUrl.substringAfter('?'))
            assertEquals("my-preregistered-id", params["client_id"])
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun discoversViaGetProbeRelativeResourceMetadataAndOidcPathSuffix() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        val baseUrl = "http://127.0.0.1:$port"

        server.createContext("/sse") { exchange ->
            if (exchange.requestMethod.equals("POST", ignoreCase = true)) {
                // Simulate SSE / GET-only endpoint that rejects POST
                exchange.sendResponseHeaders(405, -1)
            } else {
                // Multiple WWW-Authenticate headers; second one has relative resource_metadata
                exchange.responseHeaders.add("WWW-Authenticate", """Basic realm="ignored"""")
                exchange.responseHeaders.add(
                    "WWW-Authenticate",
                    """Bearer resource_metadata="/.well-known/custom-prm", scope="read:all""""
                )
                exchange.sendResponseHeaders(401, -1)
            }
            exchange.close()
        }
        server.createContext("/.well-known/custom-prm") { exchange ->
            val body = """
                {
                  "resource": "$baseUrl/sse",
                  "authorization_servers": ["$baseUrl/oauth2"]
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        // Only mount OIDC path-suffix endpoint
        server.createContext("/oauth2/.well-known/openid-configuration") { exchange ->
            val body = """
                {
                  "issuer": "$baseUrl/oauth2",
                  "authorization_endpoint": "$baseUrl/oauth2/authorize",
                  "token_endpoint": "$baseUrl/oauth2/token",
                  "registration_endpoint": "$baseUrl/oauth2/register",
                  "code_challenge_methods_supported": ["S256"]
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        var dcrCalls = 0
        server.createContext("/oauth2/register") { exchange ->
            dcrCalls++
            val reqBody = exchange.requestBody.readBytes().toString(Charsets.UTF_8)
            if (reqBody.contains("refresh_token")) {
                val err = """{"error":"invalid_client_metadata","error_description":"refresh_token unsupported"}"""
                    .toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(400, err.size.toLong())
                exchange.responseBody.use { it.write(err) }
            } else {
                val ok = """{"client_id":"dcr-fallback-id"}""".toByteArray(Charsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(201, ok.size.toLong())
                exchange.responseBody.use { it.write(ok) }
            }
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)
            val start = client.prepareAuthorization(
                endpointUrl = "$baseUrl/sse",
                serverName = "Cloudflare-like SSE"
            ).getOrThrow()

            assertEquals(2, dcrCalls)
            assertEquals("dcr-fallback-id", start.session.clientId)
            assertEquals("$baseUrl/oauth2/authorize", start.session.metadata.authorizationEndpoint)
            assertEquals(listOf("read:all"), start.session.metadata.scopes)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun reportsHttp403InsteadOfMisleadingNoOAuthMessage() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val port = server.address.port
        val baseUrl = "http://127.0.0.1:$port"

        server.createContext("/mcp") { exchange ->
            exchange.sendResponseHeaders(403, -1)
            exchange.close()
        }
        server.createContext("/.well-known/") { exchange ->
            exchange.sendResponseHeaders(403, -1)
            exchange.close()
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)
            val result = client.discoverOAuth("$baseUrl/mcp")
            assertTrue(result.isFailure)
            val message = result.exceptionOrNull()?.message.orEmpty()
            assertTrue("Expected HTTP 403 diagnostic, got: $message", message.contains("HTTP 403"))
        } finally {
            server.stop(0)
        }
    }

    private fun parseForm(raw: String): Map<String, String> =
        raw.split('&')
            .mapNotNull { entry ->
                val idx = entry.indexOf('=')
                if (idx <= 0) return@mapNotNull null
                val k = URLDecoder.decode(entry.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(entry.substring(idx + 1), "UTF-8")
                k to v
            }
            .toMap()
}
