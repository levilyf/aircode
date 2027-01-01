package com.example.marketplace

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

const val MCP_OAUTH_REDIRECT_SCHEME = "aircode"
const val MCP_OAUTH_REDIRECT_HOST = "oauth"
const val MCP_OAUTH_REDIRECT_PATH = "/callback"
const val MCP_OAUTH_REDIRECT_URI = "$MCP_OAUTH_REDIRECT_SCHEME://$MCP_OAUTH_REDIRECT_HOST$MCP_OAUTH_REDIRECT_PATH"

data class McpOAuthMetadata(
    val resourceUrl: String,
    val authorizationServer: String,
    val authorizationEndpoint: String,
    val tokenEndpoint: String,
    val registrationEndpoint: String? = null,
    val scopes: List<String> = emptyList(),
    val supportsPkceS256: Boolean = true
)

data class PendingMcpOAuthSession(
    val state: String,
    val codeVerifier: String,
    val metadata: McpOAuthMetadata,
    val clientId: String,
    val clientSecret: String? = null,
    val endpoint: String,
    val serverName: String,
    val listing: RemoteMcpListing? = null,
    val existingServerId: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class McpOAuthStartResult(
    val authorizationUrl: String,
    val session: PendingMcpOAuthSession
)

data class McpOAuthTokenResult(
    val accessToken: String,
    val tokenType: String = "Bearer",
    val refreshToken: String? = null,
    val expiresInSeconds: Long? = null,
    val scope: String? = null
) {
    fun toAuthorizationHeaderValue(): String {
        val scheme = tokenType.trim().ifBlank { "Bearer" }
        val normalized = if (scheme.equals("bearer", ignoreCase = true)) "Bearer" else scheme
        return "$normalized $accessToken"
    }
}

sealed interface McpOAuthUiState {
    data object Idle : McpOAuthUiState
    data class Discovering(val targetKey: String) : McpOAuthUiState
    data class AwaitingBrowser(val targetKey: String, val authorizationHost: String) : McpOAuthUiState
    data class Exchanging(val targetKey: String) : McpOAuthUiState
    data class Error(val targetKey: String, val message: String, val needsClientId: Boolean = false) : McpOAuthUiState
}

class McpOAuthClientIdRequiredException(
    val authorizationHost: String,
    message: String
) : IllegalStateException(message)

/**
 * Spec-compliant MCP OAuth 2.1 + PKCE (S256) client.
 *
 * Implements:
 * - RFC 9728 Protected Resource Metadata discovery (via WWW-Authenticate or .well-known)
 * - RFC 8414 Authorization Server Metadata (with OpenID Connect discovery fallback)
 * - RFC 7591 Dynamic Client Registration (or optional pre-registered Client ID)
 * - Authorization Code with PKCE S256 and strict constant-time state verification
 */
class McpOAuthClient(
    private val client: OkHttpClient = defaultOAuthClient(),
    private val requireHttps: Boolean = true,
    private val redirectUri: String = MCP_OAUTH_REDIRECT_URI
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val secureRandom = SecureRandom()

    suspend fun discoverOAuth(endpointUrl: String): Result<McpOAuthMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val safeEndpoint = MarketplaceSecurity.validateRemoteUrl(endpointUrl, requireHttps = requireHttps)
            val parsedEndpoint = safeEndpoint.toHttpUrlOrNull()
                ?: throw IllegalArgumentException("Invalid MCP server URL.")

            val explicitResourceMetadataUrls = mutableListOf<String>()
            var wwwAuthScope: String? = null
            val probeDiagnostics = mutableListOf<String>()

            // 1. Lightweight unauthenticated probes (POST initialize, then GET fallback for SSE / 405 endpoints)
            // to capture WWW-Authenticate (RFC 9728) and Link headers across multiple header lines.
            val probeBody = """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"AirCode","version":"1.0"}}}"""
                .toRequestBody(jsonMediaType)
            val postProbeReq = Request.Builder()
                .url(safeEndpoint)
                .header("Accept", "application/json, text/event-stream")
                .header("MCP-Protocol-Version", "2025-03-26")
                .header("User-Agent", OAUTH_USER_AGENT)
                .post(probeBody)
                .build()
            probeForAuthChallenges(
                req = postProbeReq,
                baseUrl = parsedEndpoint,
                methodLabel = "POST",
                discoveredMetadataUrls = explicitResourceMetadataUrls,
                onScopeFound = { if (wwwAuthScope.isNullOrBlank()) wwwAuthScope = it },
                diagnostics = probeDiagnostics
            )

            if (explicitResourceMetadataUrls.isEmpty()) {
                val getProbeReq = Request.Builder()
                    .url(safeEndpoint)
                    .header("Accept", "text/event-stream, application/json, */*;q=0.5")
                    .header("MCP-Protocol-Version", "2025-03-26")
                    .header("User-Agent", OAUTH_USER_AGENT)
                    .get()
                    .build()
                probeForAuthChallenges(
                    req = getProbeReq,
                    baseUrl = parsedEndpoint,
                    methodLabel = "GET",
                    discoveredMetadataUrls = explicitResourceMetadataUrls,
                    onScopeFound = { if (wwwAuthScope.isNullOrBlank()) wwwAuthScope = it },
                    diagnostics = probeDiagnostics
                )
            }

            // 2. Discover Protected Resource Metadata (RFC 9728).
            val prmCandidates = buildProtectedResourceMetadataCandidates(parsedEndpoint, explicitResourceMetadataUrls)
            val prmDiagnostics = mutableListOf<String>()
            var prmJson: JsonObject? = null
            for (candidate in prmCandidates) {
                val outcome = fetchJsonDetailed(candidate)
                val obj = outcome.json
                if (obj != null && (obj["authorization_servers"] is JsonArray || obj.string("resource") != null)) {
                    prmJson = obj
                    break
                }
                prmDiagnostics.add(formatFetchDiagnostic(outcome))
            }

            val advertisedAuthServers = (prmJson?.get("authorization_servers") as? JsonArray)
                ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()
            val endpointOrigin = originOf(parsedEndpoint)
            val authServers = (advertisedAuthServers + endpointOrigin).distinct()

            val prmScopes = (prmJson?.get("scopes_supported") as? JsonArray)
                ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()

            // 3. Discover Authorization Server Metadata (RFC 8414 / OIDC Core Discovery 1.0).
            val asDiagnostics = mutableListOf<String>()
            var selectedAuthServer: String? = null
            var asJson: JsonObject? = null
            for (rawAuthServer in authServers) {
                val safeAs = runCatching {
                    val resolved = parsedEndpoint.resolve(rawAuthServer)?.toString() ?: rawAuthServer
                    MarketplaceSecurity.validateRemoteUrl(resolved, requireHttps = requireHttps)
                }.getOrNull() ?: continue
                val parsedAs = safeAs.toHttpUrlOrNull() ?: continue
                for (metaUrl in buildAuthServerMetadataCandidates(parsedAs)) {
                    val outcome = fetchJsonDetailed(metaUrl)
                    val obj = outcome.json
                    if (obj != null && obj.string("authorization_endpoint") != null && obj.string("token_endpoint") != null) {
                        selectedAuthServer = safeAs
                        asJson = obj
                        break
                    }
                    asDiagnostics.add(formatFetchDiagnostic(outcome))
                }
                if (asJson != null) break
            }

            if (asJson == null || selectedAuthServer == null) {
                val detailParts = buildList {
                    if (asDiagnostics.any { it.contains("HTTP 403") } || prmDiagnostics.any { it.contains("HTTP 403") }) {
                        add("Server returned HTTP 403 (access denied or bot protection) while checking OAuth metadata.")
                    } else if (asDiagnostics.any { it.contains("timed out", ignoreCase = true) } || prmDiagnostics.any { it.contains("timed out", ignoreCase = true) }) {
                        add("Timed out while fetching OAuth metadata.")
                    }
                    val summary = (asDiagnostics.take(2) + prmDiagnostics.take(1) + probeDiagnostics.take(1))
                        .filter { it.isNotBlank() }
                        .joinToString("; ")
                    if (summary.isNotBlank()) add("Checked: $summary")
                }
                val message = if (detailParts.isNotEmpty()) {
                    "Could not discover OAuth 2.1 metadata for ${parsedEndpoint.host}. ${detailParts.joinToString(" ")} You can retry or use a Bearer token."
                } else {
                    "This MCP server does not advertise OAuth 2.1 authorization metadata. Use a Bearer token or API key instead."
                }
                error(message)
            }

            val parsedSelectedAs = selectedAuthServer.toHttpUrlOrNull()
            val authEndpoint = resolveAndValidateUrl(
                raw = asJson.string("authorization_endpoint")!!,
                base = parsedSelectedAs
            )
            val tokenEndpoint = resolveAndValidateUrl(
                raw = asJson.string("token_endpoint")!!,
                base = parsedSelectedAs
            )
            val regEndpoint = asJson.string("registration_endpoint")?.let { raw ->
                runCatching { resolveAndValidateUrl(raw, parsedSelectedAs) }.getOrNull()
            }

            val challengeMethods = (asJson["code_challenge_methods_supported"] as? JsonArray)
                ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.uppercase() }
                .orEmpty()
            val supportsS256 = challengeMethods.isEmpty() || "S256" in challengeMethods
            if (!supportsS256) {
                error("Server OAuth metadata does not support PKCE S256 required by Air Code.")
            }

            val asScopes = (asJson["scopes_supported"] as? JsonArray)
                ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()

            val effectiveScopes = when {
                !wwwAuthScope.isNullOrBlank() -> wwwAuthScope.split(Regex("\\s+")).filter { it.isNotBlank() }
                prmScopes.isNotEmpty() -> prmScopes
                else -> asScopes
            }.distinct()

            McpOAuthMetadata(
                resourceUrl = prmJson?.string("resource")?.takeIf { it.isNotBlank() } ?: safeEndpoint,
                authorizationServer = selectedAuthServer,
                authorizationEndpoint = authEndpoint,
                tokenEndpoint = tokenEndpoint,
                registrationEndpoint = regEndpoint,
                scopes = effectiveScopes,
                supportsPkceS256 = true
            )
        }
    }

    suspend fun prepareAuthorization(
        endpointUrl: String,
        serverName: String,
        listing: RemoteMcpListing? = null,
        existingServerId: String? = null,
        customClientId: String? = null,
        requestedScopes: List<String>? = null
    ): Result<McpOAuthStartResult> = withContext(Dispatchers.IO) {
        val metadata = discoverOAuth(endpointUrl).getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val cleanCustomClientId = customClientId?.trim().orEmpty()
            val (clientId, clientSecret) = when {
                cleanCustomClientId.isNotEmpty() -> cleanCustomClientId to null
                !metadata.registrationEndpoint.isNullOrBlank() -> {
                    registerDynamicClient(metadata.registrationEndpoint).getOrElse { regErr ->
                        val authHost = metadata.authorizationEndpoint.toHttpUrlOrNull()?.host ?: "this provider"
                        throw McpOAuthClientIdRequiredException(
                            authorizationHost = authHost,
                            message = "${regErr.message ?: "Automatic OAuth registration was declined."} Enter a custom Client ID or use a Bearer token."
                        )
                    }
                }
                else -> {
                    val authHost = metadata.authorizationEndpoint.toHttpUrlOrNull()?.host ?: "this provider"
                    throw McpOAuthClientIdRequiredException(
                        authorizationHost = authHost,
                        message = "$authHost supports OAuth but doesn't offer automatic client registration. Enter a pre-registered OAuth Client ID or paste a Bearer token."
                    )
                }
            }

            val codeVerifier = randomUrlSafeToken(32)
            val codeChallenge = sha256Base64Url(codeVerifier)
            val state = randomUrlSafeToken(24)

            val scopesToRequest = (requestedScopes ?: metadata.scopes).filter { it.isNotBlank() }
            val authHttpUrl = metadata.authorizationEndpoint.toHttpUrlOrNull()
                ?: throw IllegalArgumentException("Invalid authorization endpoint URL.")

            val urlBuilder = authHttpUrl.newBuilder()
                .addQueryParameter("response_type", "code")
                .addQueryParameter("client_id", clientId)
                .addQueryParameter("redirect_uri", redirectUri)
                .addQueryParameter("code_challenge", codeChallenge)
                .addQueryParameter("code_challenge_method", "S256")
                .addQueryParameter("state", state)
                .addQueryParameter("resource", metadata.resourceUrl)

            if (scopesToRequest.isNotEmpty()) {
                urlBuilder.addQueryParameter("scope", scopesToRequest.joinToString(" "))
            }

            val session = PendingMcpOAuthSession(
                state = state,
                codeVerifier = codeVerifier,
                metadata = metadata,
                clientId = clientId,
                clientSecret = clientSecret,
                endpoint = endpointUrl,
                serverName = serverName,
                listing = listing,
                existingServerId = existingServerId
            )
            McpOAuthStartResult(authorizationUrl = urlBuilder.build().toString(), session = session)
        }
    }

    suspend fun exchangeAuthorizationCode(
        session: PendingMcpOAuthSession,
        callbackUriString: String
    ): Result<McpOAuthTokenResult> = withContext(Dispatchers.IO) {
        runCatching {
            val callbackParams = parseQueryParams(callbackUriString)
            val returnedError = callbackParams["error"]
            if (!returnedError.isNullOrBlank()) {
                val desc = callbackParams["error_description"].orEmpty().ifBlank { returnedError }
                error("OAuth authorization declined: $desc")
            }

            val returnedState = callbackParams["state"].orEmpty()
            if (returnedState.isEmpty() || !MessageDigest.isEqual(
                    returnedState.toByteArray(Charsets.UTF_8),
                    session.state.toByteArray(Charsets.UTF_8)
                )
            ) {
                throw SecurityException("OAuth state mismatch. Authorization cancelled for security.")
            }

            val code = callbackParams["code"].orEmpty()
            require(code.isNotBlank()) { "OAuth callback did not contain an authorization code." }

            val formBuilder = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", redirectUri)
                .add("client_id", session.clientId)
                .add("code_verifier", session.codeVerifier)
                .add("resource", session.metadata.resourceUrl)

            session.clientSecret?.takeIf { it.isNotBlank() }?.let {
                formBuilder.add("client_secret", it)
            }

            val req = Request.Builder()
                .url(MarketplaceSecurity.validateRemoteUrl(session.metadata.tokenEndpoint, requireHttps = requireHttps))
                .header("Accept", "application/json")
                .header("User-Agent", OAUTH_USER_AGENT)
                .post(formBuilder.build())
                .build()

            MarketplaceSecurity.executeWithSafeRedirects(client, req, requireHttps = requireHttps).use { resp ->
                val body = MarketplaceSecurity.readLimitedBody(resp, 512 * 1024L)
                val parsed = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                if (!resp.isSuccessful) {
                    val errDesc = parsed?.string("error_description")
                        ?: parsed?.string("error")
                        ?: "HTTP ${resp.code}"
                    error("Token exchange failed: $errDesc")
                }
                val tokenObj = parsed ?: error("OAuth server returned invalid JSON.")
                val accessToken = tokenObj.string("access_token")
                    ?: error("OAuth token response was missing access_token.")
                McpOAuthTokenResult(
                    accessToken = accessToken,
                    tokenType = tokenObj.string("token_type") ?: "Bearer",
                    refreshToken = tokenObj.string("refresh_token"),
                    expiresInSeconds = tokenObj.string("expires_in")?.toLongOrNull(),
                    scope = tokenObj.string("scope")
                )
            }
        }
    }

    private fun registerDynamicClient(registrationEndpoint: String): Result<Pair<String, String?>> = runCatching {
        val safeRegUrl = MarketplaceSecurity.validateRemoteUrl(registrationEndpoint, requireHttps = requireHttps)
        val firstAttempt = executeDcr(safeRegUrl, includeRefreshTokenGrant = true)
        if (firstAttempt.isSuccess) return@runCatching firstAttempt.getOrThrow()

        val firstMsg = firstAttempt.exceptionOrNull()?.message.orEmpty()
        if (firstMsg.contains("HTTP 400") || firstMsg.contains("grant_type", ignoreCase = true)) {
            return@runCatching executeDcr(safeRegUrl, includeRefreshTokenGrant = false).getOrThrow()
        }
        throw firstAttempt.exceptionOrNull()!!
    }

    private fun executeDcr(
        safeRegUrl: String,
        includeRefreshTokenGrant: Boolean
    ): Result<Pair<String, String?>> = runCatching {
        val payload = buildJsonObject {
            put("client_name", "Air Code")
            put("redirect_uris", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(redirectUri)) })
            put("grant_types", buildJsonArray {
                add(kotlinx.serialization.json.JsonPrimitive("authorization_code"))
                if (includeRefreshTokenGrant) {
                    add(kotlinx.serialization.json.JsonPrimitive("refresh_token"))
                }
            })
            put("response_types", buildJsonArray {
                add(kotlinx.serialization.json.JsonPrimitive("code"))
            })
            put("token_endpoint_auth_method", "none")
        }.toString().toRequestBody(jsonMediaType)

        val req = Request.Builder()
            .url(safeRegUrl)
            .header("Accept", "application/json")
            .header("User-Agent", OAUTH_USER_AGENT)
            .post(payload)
            .build()

        MarketplaceSecurity.executeWithSafeRedirects(client, req, requireHttps = requireHttps).use { resp ->
            val body = MarketplaceSecurity.readLimitedBody(resp, 256 * 1024L)
            if (!resp.isSuccessful) {
                val errObj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                val errDetail = errObj?.string("error_description") ?: errObj?.string("error")
                val suffix = if (!errDetail.isNullOrBlank()) " ($errDetail)" else ""
                error("Dynamic client registration returned HTTP ${resp.code}$suffix.")
            }
            val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                ?: error("Dynamic client registration returned invalid JSON.")
            val clientId = obj.string("client_id")
                ?: error("Dynamic client registration response did not include client_id.")
            clientId to obj.string("client_secret")
        }
    }

    private data class JsonFetchOutcome(
        val url: String,
        val json: JsonObject? = null,
        val statusCode: Int? = null,
        val error: String? = null
    )

    private fun probeForAuthChallenges(
        req: Request,
        baseUrl: HttpUrl,
        methodLabel: String,
        discoveredMetadataUrls: MutableList<String>,
        onScopeFound: (String) -> Unit,
        diagnostics: MutableList<String>
    ) {
        try {
            client.newCall(req).execute().use { resp ->
                val challenges = resp.headers("WWW-Authenticate")
                for (challenge in challenges) {
                    if (challenge.isBlank()) continue
                    parseAuthHeaderParam(challenge, "resource_metadata")?.let { raw ->
                        runCatching { resolveAndValidateUrl(raw, baseUrl) }.getOrNull()?.let { safe ->
                            if (safe !in discoveredMetadataUrls) discoveredMetadataUrls.add(safe)
                        }
                    }
                    parseAuthHeaderParam(challenge, "scope")?.takeIf { it.isNotBlank() }?.let(onScopeFound)
                }
                val linkHeaders = resp.headers("Link")
                for (link in linkHeaders) {
                    parseLinkHeaderResourceMetadata(link)?.let { raw ->
                        runCatching { resolveAndValidateUrl(raw, baseUrl) }.getOrNull()?.let { safe ->
                            if (safe !in discoveredMetadataUrls) discoveredMetadataUrls.add(safe)
                        }
                    }
                }
                if (discoveredMetadataUrls.isEmpty()) {
                    diagnostics.add("$methodLabel ${baseUrl.encodedPath.ifBlank { "/" }} -> HTTP ${resp.code}")
                }
            }
        } catch (t: Throwable) {
            diagnostics.add("$methodLabel probe failed: ${MarketplaceSecurity.sanitizeThrowableMessage(t)}")
        }
    }

    private fun fetchJsonDetailed(url: String): JsonFetchOutcome {
        return try {
            val safeUrl = MarketplaceSecurity.validateRemoteUrl(url, requireHttps = requireHttps)
            val req = Request.Builder()
                .url(safeUrl)
                .header("Accept", "application/json, */*;q=0.5")
                .header("User-Agent", OAUTH_USER_AGENT)
                .get()
                .build()
            MarketplaceSecurity.executeWithSafeRedirects(client, req, requireHttps = requireHttps).use { resp ->
                if (!resp.isSuccessful) {
                    return JsonFetchOutcome(url = safeUrl, statusCode = resp.code)
                }
                val body = MarketplaceSecurity.readLimitedBody(resp, 256 * 1024L)
                if (body.isBlank()) {
                    return JsonFetchOutcome(url = safeUrl, statusCode = resp.code, error = "empty response")
                }
                val parsed = json.parseToJsonElement(body) as? JsonObject
                    ?: return JsonFetchOutcome(url = safeUrl, statusCode = resp.code, error = "non-object JSON")
                JsonFetchOutcome(url = safeUrl, json = parsed, statusCode = resp.code)
            }
        } catch (t: Throwable) {
            JsonFetchOutcome(url = url, error = MarketplaceSecurity.sanitizeThrowableMessage(t))
        }
    }

    private fun formatFetchDiagnostic(outcome: JsonFetchOutcome): String {
        val path = outcome.url.toHttpUrlOrNull()?.encodedPath ?: outcome.url
        return when {
            outcome.statusCode != null && outcome.error != null -> "$path -> HTTP ${outcome.statusCode} (${outcome.error})"
            outcome.statusCode != null -> "$path -> HTTP ${outcome.statusCode}"
            outcome.error != null -> "$path -> ${outcome.error}"
            else -> "$path -> no metadata"
        }
    }

    private fun resolveAndValidateUrl(raw: String, base: HttpUrl?): String {
        val trimmed = raw.trim()
        val resolved = if (base != null) base.resolve(trimmed)?.toString() ?: trimmed else trimmed
        return MarketplaceSecurity.validateRemoteUrl(resolved, requireHttps = requireHttps)
    }

    private fun buildProtectedResourceMetadataCandidates(
        endpoint: HttpUrl,
        explicitUrls: List<String>
    ): List<String> = buildList {
        explicitUrls.forEach { raw ->
            runCatching { resolveAndValidateUrl(raw, endpoint) }.getOrNull()?.let(::add)
        }
        val origin = originOf(endpoint)
        val path = endpoint.encodedPath.trimEnd('/')
        if (path.isNotEmpty() && path != "/") {
            add("$origin/.well-known/oauth-protected-resource$path")
            add("$origin$path/.well-known/oauth-protected-resource")
        }
        add("$origin/.well-known/oauth-protected-resource")
    }.distinct()

    private fun buildAuthServerMetadataCandidates(authServer: HttpUrl): List<String> {
        val origin = originOf(authServer)
        val path = authServer.encodedPath.trimEnd('/')
        return buildList {
            if (path.isNotEmpty() && path != "/") {
                // RFC 8414 path insertion + OIDC Core Discovery 1.0 path append
                add("$origin/.well-known/oauth-authorization-server$path")
                add("$origin/.well-known/openid-configuration$path")
                add("$origin$path/.well-known/openid-configuration")
                add("$origin$path/.well-known/oauth-authorization-server")
            }
            add("$origin/.well-known/oauth-authorization-server")
            add("$origin/.well-known/openid-configuration")
        }.distinct()
    }

    private fun originOf(url: HttpUrl): String {
        val defaultPort = HttpUrl.defaultPort(url.scheme)
        val portSuffix = if (url.port != defaultPort) ":${url.port}" else ""
        return "${url.scheme}://${url.host}$portSuffix"
    }

    private fun parseAuthHeaderParam(header: String, name: String): String? {
        val doubleQuoted = Regex("""\b$name\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE).find(header)
        if (doubleQuoted != null) return doubleQuoted.groupValues[1].trim()
        val singleQuoted = Regex("""\b$name\s*=\s*'([^']+)'""", RegexOption.IGNORE_CASE).find(header)
        if (singleQuoted != null) return singleQuoted.groupValues[1].trim()
        val unquoted = Regex("""\b$name\s*=\s*([^\s,;]+)""", RegexOption.IGNORE_CASE).find(header)
        return unquoted?.groupValues?.getOrNull(1)?.trim()?.trim('"', '\'')
    }

    private fun parseLinkHeaderResourceMetadata(linkHeader: String): String? {
        val match = Regex("""<([^>]+)>\s*;[^,]*\brel\s*=\s*"?oauth-protected-resource"?""", RegexOption.IGNORE_CASE)
            .find(linkHeader)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun parseQueryParams(uriString: String): Map<String, String> {
        val query = uriString.substringAfter('?', "").substringBefore('#')
        if (query.isBlank()) return emptyMap()
        return query.split('&')
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) return@mapNotNull null
                val key = java.net.URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val value = java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                key to value
            }
            .toMap()
    }

    private fun randomUrlSafeToken(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    companion object {
        private const val OAUTH_USER_AGENT = "AirCode/1.0 (Android; MCP OAuth Client)"

        fun isOAuthCallbackUri(uriString: String?): Boolean {
            if (uriString.isNullOrBlank()) return false
            val lower = uriString.trim().lowercase()
            return lower.startsWith("$MCP_OAUTH_REDIRECT_SCHEME://$MCP_OAUTH_REDIRECT_HOST$MCP_OAUTH_REDIRECT_PATH")
        }

        fun defaultOAuthClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
