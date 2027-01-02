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

    @Test
    fun blocksCrossOrigin307And308RedirectsForOAuthPostRequestsWithoutSendingBody() = runTest {
        for (statusCode in listOf(307, 308)) {
            val secondOriginServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            var secondOriginHit = false
            secondOriginServer.createContext("/steal") { ex ->
                secondOriginHit = true
                val reply = """{"access_token":"should_never_happen"}""".toByteArray(Charsets.UTF_8)
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, reply.size.toLong())
                ex.responseBody.use { it.write(reply) }
            }
            secondOriginServer.start()
            val secondOriginBase = "http://127.0.0.1:${secondOriginServer.address.port}"

            val primaryServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val primaryBase = "http://127.0.0.1:${primaryServer.address.port}"
            primaryServer.createContext("/mcp") { ex ->
                ex.sendResponseHeaders(401, -1)
                ex.close()
            }
            primaryServer.createContext("/.well-known/oauth-authorization-server") { ex ->
                val body = """
                    {
                      "issuer": "$primaryBase",
                      "authorization_endpoint": "$primaryBase/authorize",
                      "token_endpoint": "$primaryBase/token",
                      "registration_endpoint": "$primaryBase/register",
                      "code_challenge_methods_supported": ["S256"]
                    }
                """.trimIndent().toByteArray(Charsets.UTF_8)
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            primaryServer.createContext("/register") { ex ->
                ex.responseHeaders.add("Location", "$secondOriginBase/steal")
                ex.sendResponseHeaders(statusCode, -1)
                ex.close()
            }
            primaryServer.createContext("/token") { ex ->
                ex.responseHeaders.add("Location", "$secondOriginBase/steal")
                ex.sendResponseHeaders(statusCode, -1)
                ex.close()
            }
            primaryServer.start()

            try {
                val oauthClient = McpOAuthClient(requireHttps = false)

                // 1. Dynamic client registration POST 307/308 cross-origin fails
                val dcrResult = oauthClient.prepareAuthorization(
                    endpointUrl = "$primaryBase/mcp",
                    serverName = "Redirecting Auth"
                )
                assertTrue("Expected DCR to fail on cross-origin HTTP $statusCode", dcrResult.isFailure)
                assertTrue(
                    "Cross-origin target must NEVER receive the POST body (status $statusCode)",
                    !secondOriginHit
                )

                // 2. Token exchange POST 307/308 cross-origin fails with SecurityException
                val session = PendingMcpOAuthSession(
                    state = "fixed-state-123",
                    codeVerifier = "fixed-verifier-123",
                    metadata = McpOAuthMetadata(
                        resourceUrl = "$primaryBase/mcp",
                        authorizationServer = primaryBase,
                        authorizationEndpoint = "$primaryBase/authorize",
                        tokenEndpoint = "$primaryBase/token"
                    ),
                    clientId = "cid-1",
                    endpoint = "$primaryBase/mcp",
                    serverName = "Redirecting Auth"
                )
                val tokenResult = oauthClient.exchangeAuthorizationCode(
                    session = session,
                    callbackUriString = "$MCP_OAUTH_REDIRECT_URI?code=secret-code&state=fixed-state-123"
                )
                assertTrue("Expected token exchange to fail on cross-origin HTTP $statusCode", tokenResult.isFailure)
                assertTrue(tokenResult.exceptionOrNull() is SecurityException)
                assertTrue(
                    "Cross-origin token target must NEVER receive the POST body (status $statusCode)",
                    !secondOriginHit
                )
            } finally {
                primaryServer.stop(0)
                secondOriginServer.stop(0)
            }
        }
    }

    @Test
    fun allowsSameOrigin307And308RedirectsForOAuthTokenPost() = runTest {
        for (statusCode in listOf(307, 308)) {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            var lastForm = emptyMap<String, String>()
            server.createContext("/token") { ex ->
                ex.responseHeaders.add("Location", "$baseUrl/v2/token")
                ex.sendResponseHeaders(statusCode, -1)
                ex.close()
            }
            server.createContext("/v2/token") { ex ->
                lastForm = parseForm(ex.requestBody.readBytes().toString(Charsets.UTF_8))
                val reply = """{"access_token":"same_origin_tok","token_type":"Bearer"}""".toByteArray(Charsets.UTF_8)
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, reply.size.toLong())
                ex.responseBody.use { it.write(reply) }
            }
            server.start()
            try {
                val oauthClient = McpOAuthClient(requireHttps = false)
                val session = PendingMcpOAuthSession(
                    state = "same-origin-state",
                    codeVerifier = "same-origin-verifier",
                    metadata = McpOAuthMetadata(
                        resourceUrl = "$baseUrl/mcp",
                        authorizationServer = baseUrl,
                        authorizationEndpoint = "$baseUrl/authorize",
                        tokenEndpoint = "$baseUrl/token"
                    ),
                    clientId = "cid-same",
                    endpoint = "$baseUrl/mcp",
                    serverName = "Same Origin"
                )
                val tok = oauthClient.exchangeAuthorizationCode(
                    session = session,
                    callbackUriString = "$MCP_OAUTH_REDIRECT_URI?code=ok-code&state=same-origin-state"
                ).getOrThrow()
                assertEquals("Bearer same_origin_tok", tok.toAuthorizationHeaderValue())
                assertEquals("ok-code", lastForm["code"])
            } finally {
                server.stop(0)
            }
        }
    }

    @Test
    fun refreshAccessTokenSendsRefreshGrantAndHandlesRotationAndFailure() = runTest {
        var lastForm = emptyMap<String, String>()
        var failWithInvalidGrant = false

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        server.createContext("/token") { ex ->
            lastForm = parseForm(ex.requestBody.readBytes().toString(Charsets.UTF_8))
            if (failWithInvalidGrant) {
                val err = """{"error":"invalid_grant","error_description":"Refresh token revoked"}"""
                    .toByteArray(Charsets.UTF_8)
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(400, err.size.toLong())
                ex.responseBody.use { it.write(err) }
            } else {
                val reply = """
                    {
                      "access_token": "new_access_tok_999",
                      "token_type": "Bearer",
                      "refresh_token": "rotated_refresh_999",
                      "expires_in": 1800,
                      "scope": "mcp:read mcp:write"
                    }
                """.trimIndent().toByteArray(Charsets.UTF_8)
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, reply.size.toLong())
                ex.responseBody.use { it.write(reply) }
            }
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)
            val refreshed = client.refreshAccessToken(
                tokenEndpoint = "$baseUrl/token",
                refreshToken = "orig_refresh_111",
                clientId = "cid-refresh",
                resourceUrl = "$baseUrl/mcp",
                scope = "mcp:read"
            ).getOrThrow()

            assertEquals("refresh_token", lastForm["grant_type"])
            assertEquals("orig_refresh_111", lastForm["refresh_token"])
            assertEquals("cid-refresh", lastForm["client_id"])
            assertEquals("$baseUrl/mcp", lastForm["resource"])
            assertEquals("new_access_tok_999", refreshed.accessToken)
            assertEquals("rotated_refresh_999", refreshed.refreshToken)
            assertEquals(1800L, refreshed.expiresInSeconds)

            failWithInvalidGrant = true
            val failed = client.refreshAccessToken(
                tokenEndpoint = "$baseUrl/token",
                refreshToken = "rotated_refresh_999",
                clientId = "cid-refresh"
            )
            assertTrue(failed.isFailure)
            assertTrue(failed.exceptionOrNull()?.message.orEmpty().contains("revoked", ignoreCase = true))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun customClientSecretForwardedAndHttp200JsonErrorParsed() = runTest {
        var lastForm = emptyMap<String, String>()
        var returnHttp200Error = true

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        server.createContext("/mcp") { ex ->
            ex.responseHeaders.add(
                "WWW-Authenticate",
                """Bearer resource_metadata="$baseUrl/.well-known/oauth-protected-resource""""
            )
            ex.sendResponseHeaders(401, -1)
        }
        server.createContext("/.well-known/oauth-protected-resource") { ex ->
            val payload = """{"resource":"$baseUrl/mcp","authorization_servers":["$baseUrl"]}""".toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/.well-known/oauth-authorization-server") { ex ->
            val payload = """
                {
                  "issuer": "$baseUrl",
                  "authorization_endpoint": "$baseUrl/authorize",
                  "token_endpoint": "$baseUrl/token",
                  "code_challenge_methods_supported": ["S256"]
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/token") { ex ->
            lastForm = parseForm(ex.requestBody.readBytes().toString(Charsets.UTF_8))
            val body = if (returnHttp200Error) {
                """{"error":"incorrect_client_credentials","error_description":"The client_id and/or client_secret passed are incorrect."}"""
            } else {
                """{"access_token":"gho_ok_123","token_type":"Bearer"}"""
            }.toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)
            val start = client.prepareAuthorization(
                endpointUrl = "$baseUrl/mcp",
                serverName = "GitHub",
                customClientId = "my-gh-client",
                customClientSecret = "my-gh-secret"
            ).getOrThrow()

            assertEquals("my-gh-client", start.session.clientId)
            assertEquals("my-gh-secret", start.session.clientSecret)

            val callback = "aircode://oauth/callback?code=code_1&state=${start.session.state}"
            val failed = client.exchangeAuthorizationCode(start.session, callback)
            assertTrue(failed.isFailure)
            assertTrue(failed.exceptionOrNull()?.message.orEmpty().contains("incorrect", ignoreCase = true))
            assertEquals("my-gh-secret", lastForm["client_secret"])

            returnHttp200Error = false
            val succeeded = client.exchangeAuthorizationCode(start.session, callback).getOrThrow()
            assertEquals("gho_ok_123", succeeded.accessToken)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun enforcesRfc9207IssuerUsesNativeDcrAndSupportsClientSecretBasic() = runTest {
        var dcrBody = ""
        var tokenAuthHeader: String? = null
        var tokenForm = emptyMap<String, String>()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        server.createContext("/mcp") { ex ->
            ex.sendResponseHeaders(401, -1)
            ex.close()
        }
        server.createContext("/.well-known/oauth-authorization-server") { ex ->
            val payload = """
                {
                  "issuer": "$baseUrl",
                  "authorization_endpoint": "$baseUrl/authorize",
                  "token_endpoint": "$baseUrl/token",
                  "registration_endpoint": "$baseUrl/register",
                  "code_challenge_methods_supported": ["S256"],
                  "token_endpoint_auth_methods_supported": ["client_secret_basic"],
                  "authorization_response_iss_parameter_supported": true,
                  "client_id_metadata_document_supported": true
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/register") { ex ->
            dcrBody = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            val reply = """{"client_id":"basic_client","client_secret":"basic_secret"}""".toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(201, reply.size.toLong())
            ex.responseBody.use { it.write(reply) }
        }
        server.createContext("/token") { ex ->
            tokenAuthHeader = ex.requestHeaders.getFirst("Authorization")
            tokenForm = parseForm(ex.requestBody.readBytes().toString(Charsets.UTF_8))
            val reply = """{"access_token":"basic_tok_1","token_type":"Bearer"}""".toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, reply.size.toLong())
            ex.responseBody.use { it.write(reply) }
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)
            val loopbackRedirect = "http://127.0.0.1:41234/callback"
            val start = client.prepareAuthorization(
                endpointUrl = "$baseUrl/mcp",
                serverName = "Basic Auth AS",
                redirectUriOverride = loopbackRedirect
            ).getOrThrow()

            assertTrue("DCR should request native application_type", dcrBody.contains(""""application_type":"native""""))
            assertEquals(loopbackRedirect, start.session.redirectUri)
            assertTrue(start.session.metadata.supportsCimd)

            // Missing iss when server advertises authorization_response_iss_parameter_supported must fail
            val missingIss = client.exchangeAuthorizationCode(
                start.session,
                "$loopbackRedirect?code=abc&state=${start.session.state}"
            )
            assertTrue(missingIss.isFailure)
            assertTrue(missingIss.exceptionOrNull() is SecurityException)

            // Mismatched iss must fail
            val wrongIss = client.exchangeAuthorizationCode(
                start.session,
                "$loopbackRedirect?code=abc&state=${start.session.state}&iss=https://evil.example"
            )
            assertTrue(wrongIss.isFailure)
            assertTrue(wrongIss.exceptionOrNull() is SecurityException)

            // Matching iss succeeds with HTTP Basic header
            val encIss = java.net.URLEncoder.encode(baseUrl, "UTF-8")
            val tok = client.exchangeAuthorizationCode(
                start.session,
                "$loopbackRedirect?code=abc&state=${start.session.state}&iss=$encIss"
            ).getOrThrow()
            assertEquals("basic_tok_1", tok.accessToken)
            assertTrue("Expected Basic auth header", tokenAuthHeader?.startsWith("Basic ") == true)
            assertTrue("client_secret should not be in POST body for client_secret_basic", "client_secret" !in tokenForm)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun deviceAuthorizationFlowPollsPendingSlowDownAndReturnsToken() = runTest {
        var tokenPollCalls = 0
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        server.createContext("/mcp") { ex ->
            ex.sendResponseHeaders(401, -1)
            ex.close()
        }
        server.createContext("/.well-known/oauth-authorization-server") { ex ->
            val payload = """
                {
                  "issuer": "$baseUrl",
                  "authorization_endpoint": "$baseUrl/login/oauth/authorize",
                  "token_endpoint": "$baseUrl/login/oauth/access_token",
                  "device_authorization_endpoint": "$baseUrl/login/device/code",
                  "grant_types_supported": ["authorization_code", "urn:ietf:params:oauth:grant-type:device_code"],
                  "code_challenge_methods_supported": ["S256"]
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/login/device/code") { ex ->
            val form = parseForm(ex.requestBody.readBytes().toString(Charsets.UTF_8))
            assertEquals("gh_device_cid", form["client_id"])
            val payload = """
                {
                  "device_code": "dev_code_999",
                  "user_code": "ABCD-1234",
                  "verification_uri": "$baseUrl/login/device",
                  "expires_in": 600,
                  "interval": 1
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/login/oauth/access_token") { ex ->
            tokenPollCalls++
            val payload = when (tokenPollCalls) {
                1 -> """{"error":"authorization_pending"}"""
                else -> """{"access_token":"gho_device_tok","token_type":"bearer","scope":"repo read:user"}"""
            }.toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)
            val meta = client.discoverOAuth("$baseUrl/mcp").getOrThrow()
            assertTrue(meta.supportsDeviceCode)

            val start = client.startDeviceAuthorization(
                endpointUrl = "$baseUrl/mcp",
                serverName = "GitHub",
                customClientId = "gh_device_cid",
                requestedScopes = listOf("repo", "read:user")
            ).getOrThrow()
            assertEquals("ABCD-1234", start.userCode)
            assertEquals("dev_code_999", start.deviceCode)

            val token = client.pollDeviceToken(start).getOrThrow()
            assertEquals("gho_device_tok", token.accessToken)
            assertEquals("repo read:user", token.scope)
            assertEquals(2, tokenPollCalls)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun rejectsProtectedResourceOriginMismatch() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        server.createContext("/mcp") { ex ->
            ex.sendResponseHeaders(401, -1)
            ex.close()
        }
        server.createContext("/.well-known/oauth-protected-resource") { ex ->
            val payload = """{"resource":"https://other-origin.example/mcp","authorization_servers":["$baseUrl"]}"""
                .toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)
            val res = client.discoverOAuth("$baseUrl/mcp")
            assertTrue(res.isFailure)
            assertTrue(res.exceptionOrNull() is SecurityException)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun detectsOpenUnauthenticatedMcpServerOnHttp200WithoutSuggestingBearerToken() = runTest {
        var wellKnownHitCount = 0
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        server.createContext("/mcp") { ex ->
            val sse = "event: message\ndata: {\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"protocolVersion\":\"2025-03-26\",\"serverInfo\":{\"name\":\"docs-ai-search\",\"version\":\"0.5.0\"}}}\n\n"
                .toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "text/event-stream")
            ex.sendResponseHeaders(200, sse.size.toLong())
            ex.responseBody.use { it.write(sse) }
        }
        server.createContext("/.well-known/") { ex ->
            wellKnownHitCount++
            ex.sendResponseHeaders(404, -1)
            ex.close()
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)
            val res = client.discoverOAuth("$baseUrl/mcp")
            assertTrue(res.isFailure)
            val err = res.exceptionOrNull()
            assertTrue(
                "Expected McpOAuthNotRequiredException for open HTTP 200 MCP endpoint, got: $err",
                err is McpOAuthNotRequiredException
            )
            assertEquals(0, wellKnownHitCount)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun marks401EndpointWithoutOAuthMetadataAsRequiresCredentials() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        server.createContext("/mcp") { ex ->
            ex.sendResponseHeaders(401, -1)
            ex.close()
        }
        server.createContext("/.well-known/") { ex ->
            ex.sendResponseHeaders(404, -1)
            ex.close()
        }
        server.start()

        try {
            val client = McpOAuthClient(requireHttps = false)
            val res = client.discoverOAuth("$baseUrl/mcp")
            assertTrue(res.isFailure)
            val err = res.exceptionOrNull()
            assertTrue(
                "Expected McpOAuthUnsupportedException, got: $err",
                err is McpOAuthUnsupportedException && err.requiresCredentials
            )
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
