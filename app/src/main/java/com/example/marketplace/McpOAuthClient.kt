package com.example.marketplace

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.ByteString.Companion.toByteString
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

const val MCP_OAUTH_REDIRECT_SCHEME = "aircode"
const val MCP_OAUTH_REDIRECT_HOST = "oauth"
const val MCP_OAUTH_REDIRECT_PATH = "/callback"
const val MCP_OAUTH_REDIRECT_URI = "$MCP_OAUTH_REDIRECT_SCHEME://$MCP_OAUTH_REDIRECT_HOST$MCP_OAUTH_REDIRECT_PATH"
const val MCP_OAUTH_DEVICE_GRANT_TYPE = "urn:ietf:params:oauth:grant-type:device_code"

data class McpOAuthMetadata(
    val resourceUrl: String,
    val authorizationServer: String,
    val authorizationEndpoint: String,
    val tokenEndpoint: String,
    val registrationEndpoint: String? = null,
    val scopes: List<String> = emptyList(),
    val supportsPkceS256: Boolean = true,
    val issuer: String = authorizationServer,
    val deviceAuthorizationEndpoint: String? = null,
    val clientIdMetadataDocumentSupported: Boolean = false,
    val tokenEndpointAuthMethodsSupported: List<String> = emptyList(),
    val grantTypesSupported: List<String> = emptyList(),
    val authorizationResponseIssParameterSupported: Boolean = false
) {
    val supportsAutoRegistration: Boolean
        get() = !registrationEndpoint.isNullOrBlank()

    val supportsCimd: Boolean
        get() = clientIdMetadataDocumentSupported

    val supportsDeviceCode: Boolean
        get() = !deviceAuthorizationEndpoint.isNullOrBlank() &&
            (grantTypesSupported.isEmpty() || MCP_OAUTH_DEVICE_GRANT_TYPE in grantTypesSupported)

    val authorizationHost: String
        get() = authorizationEndpoint.toHttpUrlOrNull()?.host ?: "this provider"
}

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
    val redirectUri: String = MCP_OAUTH_REDIRECT_URI,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class McpOAuthStartResult(
    val authorizationUrl: String,
    val session: PendingMcpOAuthSession
)

data class McpDeviceAuthStart(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val verificationUriComplete: String? = null,
    val expiresInSeconds: Long = 900,
    val intervalSeconds: Long = 5,
    val metadata: McpOAuthMetadata,
    val clientId: String,
    val clientSecret: String? = null,
    val endpoint: String,
    val serverName: String,
    val listing: RemoteMcpListing? = null,
    val existingServerId: String? = null,
    val requestedScope: String? = null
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
    data class AwaitingBrowser(
        val targetKey: String,
        val authorizationHost: String,
        val redirectUri: String = MCP_OAUTH_REDIRECT_URI,
        val authorizationUrl: String = ""
    ) : McpOAuthUiState
    data class AwaitingDeviceCode(
        val targetKey: String,
        val authorizationHost: String,
        val userCode: String,
        val verificationUri: String,
        val verificationUriComplete: String? = null
    ) : McpOAuthUiState
    data class Exchanging(val targetKey: String) : McpOAuthUiState
    data class Error(
        val targetKey: String,
        val message: String,
        val needsClientId: Boolean = false,
        val noAuthRequired: Boolean = false
    ) : McpOAuthUiState
}

class McpOAuthClientIdRequiredException(
    val authorizationHost: String,
    message: String,
    val supportsDeviceCode: Boolean = false,
    val supportsCimd: Boolean = false
) : IllegalStateException(message)

class McpOAuthNotRequiredException(
    val endpointHost: String,
    message: String = "$endpointHost does not require authentication — connect directly without OAuth or a Bearer token."
) : IllegalStateException(message)

class McpOAuthUnsupportedException(
    val endpointHost: String,
    val requiresCredentials: Boolean,
    message: String
) : IllegalStateException(message)

/**
 * Spec-compliant MCP OAuth 2.1 + PKCE (S256) & RFC 8628 Device Flow client,
 * aligned with Pi's (`@earendil-works/pi-mcp`) MCP OAuth implementation.
 *
 * Implements:
 * - RFC 9728 Protected Resource Metadata discovery & resource validation
 * - RFC 8414 Authorization Server Metadata (with OIDC discovery & issuer verification)
 * - RFC 7591 Dynamic Client Registration (`application_type: "native"`)
 * - Client ID Metadata Document (CIMD) capability detection & HTTPS Client ID support
 * - Loopback (`http://127.0.0.1:<port>/callback`), pasted redirect URL, and `aircode://oauth/callback`
 * - Authorization Code + PKCE S256 with RFC 9207 `iss` and constant-time `state` verification
 * - RFC 6749 `client_secret_basic` / `client_secret_post` / `none` token endpoint auth
 * - RFC 8628 OAuth 2.0 Device Authorization Grant (`device_authorization_endpoint`)
 */
class McpOAuthClient(
    private val client: OkHttpClient = defaultOAuthClient(),
    private val requireHttps: Boolean = true,
    private val redirectUri: String = MCP_OAUTH_REDIRECT_URI,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val secureRandom = SecureRandom()

    suspend fun discoverOAuth(
        endpointUrl: String,
        authServerMetadataUrlOverride: String? = null
    ): Result<McpOAuthMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            val safeEndpoint = MarketplaceSecurity.validateRemoteUrl(endpointUrl, requireHttps = requireHttps)
            val parsedEndpoint = safeEndpoint.toHttpUrlOrNull()
                ?: throw IllegalArgumentException("Invalid MCP server URL.")

            val explicitResourceMetadataUrls = mutableListOf<String>()
            var wwwAuthScope: String? = null
            val probeDiagnostics = mutableListOf<String>()
            var sawUnauthorizedChallenge = false
            var sawOpenProbeSuccess = false

            // 1. Lightweight unauthenticated probes (POST initialize, then GET fallback for SSE / 405 endpoints)
            val probeBody = """{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"AirCode","version":"1.0"}}}"""
                .toRequestBody(jsonMediaType)
            val postProbeReq = Request.Builder()
                .url(safeEndpoint)
                .header("Accept", "application/json, text/event-stream")
                .header("MCP-Protocol-Version", "2025-03-26")
                .header("User-Agent", OAUTH_USER_AGENT)
                .post(probeBody)
                .build()
            val postOutcome = probeForAuthChallenges(
                req = postProbeReq,
                baseUrl = parsedEndpoint,
                methodLabel = "POST",
                discoveredMetadataUrls = explicitResourceMetadataUrls,
                onScopeFound = { if (wwwAuthScope.isNullOrBlank()) wwwAuthScope = it },
                diagnostics = probeDiagnostics
            )
            if (postOutcome.hasAuthChallenge) {
                sawUnauthorizedChallenge = true
            } else if (postOutcome.isOpenSuccess) {
                sawOpenProbeSuccess = true
            }

            if (!sawOpenProbeSuccess && explicitResourceMetadataUrls.isEmpty()) {
                val getProbeReq = Request.Builder()
                    .url(safeEndpoint)
                    .header("Accept", "text/event-stream, application/json, */*;q=0.5")
                    .header("MCP-Protocol-Version", "2025-03-26")
                    .header("User-Agent", OAUTH_USER_AGENT)
                    .get()
                    .build()
                val getOutcome = probeForAuthChallenges(
                    req = getProbeReq,
                    baseUrl = parsedEndpoint,
                    methodLabel = "GET",
                    discoveredMetadataUrls = explicitResourceMetadataUrls,
                    onScopeFound = { if (wwwAuthScope.isNullOrBlank()) wwwAuthScope = it },
                    diagnostics = probeDiagnostics
                )
                if (getOutcome.hasAuthChallenge) {
                    sawUnauthorizedChallenge = true
                } else if (getOutcome.isOpenSuccess) {
                    sawOpenProbeSuccess = true
                }
            }

            if (sawOpenProbeSuccess && !sawUnauthorizedChallenge && authServerMetadataUrlOverride.isNullOrBlank()) {
                throw McpOAuthNotRequiredException(endpointHost = parsedEndpoint.host)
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

            val validatedResource = selectResourceUrl(
                parsedEndpoint = parsedEndpoint,
                safeEndpoint = safeEndpoint,
                prmJson = prmJson
            )

            val advertisedAuthServers = (prmJson?.get("authorization_servers") as? JsonArray)
                ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()
            val endpointOrigin = originOf(parsedEndpoint)
            val authServers = (advertisedAuthServers + endpointOrigin).distinct()

            val prmScopes = (prmJson?.get("scopes_supported") as? JsonArray)
                ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
                .orEmpty()

            // 3. Discover Authorization Server Metadata (RFC 8414 / OIDC Core Discovery 1.0 or override).
            val asDiagnostics = mutableListOf<String>()
            var selectedAuthServer: String? = null
            var asJson: JsonObject? = null

            val overrideUrl = authServerMetadataUrlOverride?.trim()?.takeIf { it.isNotEmpty() }
            if (overrideUrl != null) {
                val safeMetaUrl = MarketplaceSecurity.validateRemoteUrl(overrideUrl, requireHttps = requireHttps)
                val outcome = fetchJsonDetailed(safeMetaUrl)
                val obj = outcome.json
                if (obj != null && obj.string("authorization_endpoint") != null && obj.string("token_endpoint") != null) {
                    selectedAuthServer = obj.string("issuer") ?: originOf(safeMetaUrl.toHttpUrlOrNull()!!)
                    asJson = obj
                } else {
                    asDiagnostics.add(formatFetchDiagnostic(outcome))
                }
            } else {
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
                            val metadataIssuer = obj.string("issuer")
                            if (metadataIssuer != null && !issuersMatch(metadataIssuer, safeAs)) {
                                asDiagnostics.add("${metaUrl.toHttpUrlOrNull()?.encodedPath ?: metaUrl} -> issuer mismatch ($metadataIssuer)")
                                continue
                            }
                            selectedAuthServer = safeAs
                            asJson = obj
                            break
                        }
                        asDiagnostics.add(formatFetchDiagnostic(outcome))
                    }
                    if (asJson != null) break
                }
            }

            if (asJson == null || selectedAuthServer == null) {
                if (sawOpenProbeSuccess && !sawUnauthorizedChallenge) {
                    throw McpOAuthNotRequiredException(endpointHost = parsedEndpoint.host)
                }
                val allDiags = asDiagnostics + prmDiagnostics + probeDiagnostics
                val detailParts = buildList {
                    if (allDiags.any { it.contains("HTTP 403") }) {
                        add("Server returned HTTP 403 (access denied or bot protection) while checking OAuth metadata.")
                    } else if (allDiags.any { it.contains("timed out", ignoreCase = true) }) {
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
                throw McpOAuthUnsupportedException(
                    endpointHost = parsedEndpoint.host,
                    requiresCredentials = sawUnauthorizedChallenge,
                    message = message
                )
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
            val deviceAuthEndpoint = asJson.string("device_authorization_endpoint")?.let { raw ->
                runCatching { resolveAndValidateUrl(raw, parsedSelectedAs) }.getOrNull()
            }

            val challengeMethods = (asJson["code_challenge_methods_supported"] as? JsonArray)
                ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.uppercase() }
                .orEmpty()
            val supportsS256 = challengeMethods.isEmpty() || "S256" in challengeMethods
            if (!supportsS256) {
                error("Server OAuth metadata does not support PKCE S256 required by Air Code.")
            }

            val asScopes = asJson.stringList("scopes_supported")
            val tokenAuthMethods = asJson.stringList("token_endpoint_auth_methods_supported")
            val grantTypes = asJson.stringList("grant_types_supported")
            val cimdSupported = asJson.bool("client_id_metadata_document_supported") == true
            val issParamSupported = asJson.bool("authorization_response_iss_parameter_supported") == true

            val effectiveScopes = when {
                !wwwAuthScope.isNullOrBlank() -> wwwAuthScope.split(Regex("\\s+")).filter { it.isNotBlank() }
                prmScopes.isNotEmpty() -> prmScopes
                else -> asScopes
            }.distinct()

            McpOAuthMetadata(
                resourceUrl = validatedResource,
                authorizationServer = selectedAuthServer,
                issuer = asJson.string("issuer") ?: selectedAuthServer,
                authorizationEndpoint = authEndpoint,
                tokenEndpoint = tokenEndpoint,
                registrationEndpoint = regEndpoint,
                deviceAuthorizationEndpoint = deviceAuthEndpoint,
                scopes = effectiveScopes,
                supportsPkceS256 = true,
                clientIdMetadataDocumentSupported = cimdSupported,
                tokenEndpointAuthMethodsSupported = tokenAuthMethods,
                grantTypesSupported = grantTypes,
                authorizationResponseIssParameterSupported = issParamSupported
            )
        }
    }

    suspend fun prepareAuthorization(
        endpointUrl: String,
        serverName: String,
        listing: RemoteMcpListing? = null,
        existingServerId: String? = null,
        customClientId: String? = null,
        requestedScopes: List<String>? = null,
        customClientSecret: String? = null,
        redirectUriOverride: String? = null,
        authServerMetadataUrlOverride: String? = null,
        clientName: String = "Air Code"
    ): Result<McpOAuthStartResult> = withContext(Dispatchers.IO) {
        val metadata = discoverOAuth(endpointUrl, authServerMetadataUrlOverride)
            .getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val effectiveRedirectUri = redirectUriOverride?.trim()?.takeIf { it.isNotEmpty() } ?: redirectUri
            val cleanCustomClientId = customClientId?.trim().orEmpty()
            val cleanCustomClientSecret = customClientSecret?.trim()?.takeIf { it.isNotEmpty() }

            if (cleanCustomClientId.startsWith("http://", ignoreCase = true) ||
                cleanCustomClientId.startsWith("https://", ignoreCase = true)
            ) {
                validateClientMetadataUrl(cleanCustomClientId)
            }

            val (clientId, clientSecret) = when {
                cleanCustomClientId.isNotEmpty() -> cleanCustomClientId to cleanCustomClientSecret
                !metadata.registrationEndpoint.isNullOrBlank() -> {
                    registerDynamicClient(
                        registrationEndpoint = metadata.registrationEndpoint,
                        redirectUriValue = effectiveRedirectUri,
                        clientName = clientName
                    ).getOrElse { regErr ->
                        val authHost = metadata.authorizationHost
                        throw McpOAuthClientIdRequiredException(
                            authorizationHost = authHost,
                            supportsDeviceCode = metadata.supportsDeviceCode,
                            supportsCimd = metadata.supportsCimd,
                            message = "${regErr.message ?: "Automatic OAuth registration was declined."} Enter a custom Client ID or use a Bearer token."
                        )
                    }
                }
                else -> {
                    val authHost = metadata.authorizationHost
                    val hint = buildString {
                        append("$authHost supports OAuth without dynamic client registration.")
                        if (metadata.supportsDeviceCode) {
                            append(" Enter an OAuth Client ID for Device Code or Loopback PKCE sign-in, or paste a Bearer token.")
                        } else if (metadata.supportsCimd) {
                            append(" Enter a Client ID or Client ID Metadata Document URL, or paste a Bearer token.")
                        } else {
                            append(" Enter a pre-registered OAuth Client ID or paste a Bearer token.")
                        }
                    }
                    throw McpOAuthClientIdRequiredException(
                        authorizationHost = authHost,
                        supportsDeviceCode = metadata.supportsDeviceCode,
                        supportsCimd = metadata.supportsCimd,
                        message = hint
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
                .addQueryParameter("redirect_uri", effectiveRedirectUri)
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
                existingServerId = existingServerId,
                redirectUri = effectiveRedirectUri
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

            // RFC 9207: Verify authorization response issuer matches AS issuer when provided or advertised.
            val returnedIss = callbackParams["iss"]
            if (returnedIss != null || session.metadata.authorizationResponseIssParameterSupported) {
                if (returnedIss.isNullOrBlank() || !issuersMatch(returnedIss, session.metadata.issuer)) {
                    throw SecurityException(
                        "OAuth issuer mismatch (expected ${session.metadata.issuer}, got ${returnedIss ?: "missing"})."
                    )
                }
            }

            val code = callbackParams["code"].orEmpty()
            require(code.isNotBlank()) { "OAuth callback did not contain an authorization code." }

            val formBuilder = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", session.redirectUri)
                .add("code_verifier", session.codeVerifier)
                .add("resource", session.metadata.resourceUrl)

            val reqBuilder = Request.Builder()
                .url(MarketplaceSecurity.validateRemoteUrl(session.metadata.tokenEndpoint, requireHttps = requireHttps))
                .header("Accept", "application/json")
                .header("User-Agent", OAUTH_USER_AGENT)

            applyClientAuthentication(
                reqBuilder = reqBuilder,
                formBuilder = formBuilder,
                clientId = session.clientId,
                clientSecret = session.clientSecret,
                supportedAuthMethods = session.metadata.tokenEndpointAuthMethodsSupported
            )

            val req = reqBuilder.post(formBuilder.build()).build()

            MarketplaceSecurity.executeWithSafeRedirects(client, req, requireHttps = requireHttps).use { resp ->
                parseTokenResponse(resp, failurePrefix = "Token exchange failed")
            }
        }
    }

    /**
     * Initiates RFC 8628 OAuth 2.0 Device Authorization Grant (`device_authorization_endpoint`).
     * Ideal for native clients against providers like GitHub without DCR or callback URIs.
     */
    suspend fun startDeviceAuthorization(
        endpointUrl: String,
        serverName: String,
        customClientId: String,
        customClientSecret: String? = null,
        requestedScopes: List<String>? = null,
        listing: RemoteMcpListing? = null,
        existingServerId: String? = null,
        authServerMetadataUrlOverride: String? = null
    ): Result<McpDeviceAuthStart> = withContext(Dispatchers.IO) {
        val metadata = discoverOAuth(endpointUrl, authServerMetadataUrlOverride)
            .getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val deviceEndpoint = metadata.deviceAuthorizationEndpoint
                ?: error("${metadata.authorizationHost} does not advertise an OAuth device authorization endpoint.")
            val cleanClientId = customClientId.trim()
            if (cleanClientId.isEmpty()) {
                throw McpOAuthClientIdRequiredException(
                    authorizationHost = metadata.authorizationHost,
                    supportsDeviceCode = true,
                    supportsCimd = metadata.supportsCimd,
                    message = "Enter an OAuth Client ID to authorize ${metadata.authorizationHost} with Device Code Flow."
                )
            }
            val cleanSecret = customClientSecret?.trim()?.takeIf { it.isNotEmpty() }
            val scopes = (requestedScopes ?: metadata.scopes).filter { it.isNotBlank() }
            val scopeStr = scopes.joinToString(" ").takeIf { it.isNotBlank() }

            val formBuilder = FormBody.Builder()
                .add("client_id", cleanClientId)
            if (scopeStr != null) {
                formBuilder.add("scope", scopeStr)
            }

            val req = Request.Builder()
                .url(MarketplaceSecurity.validateRemoteUrl(deviceEndpoint, requireHttps = requireHttps))
                .header("Accept", "application/json")
                .header("User-Agent", OAUTH_USER_AGENT)
                .post(formBuilder.build())
                .build()

            MarketplaceSecurity.executeWithSafeRedirects(client, req, requireHttps = requireHttps).use { resp ->
                val body = MarketplaceSecurity.readLimitedBody(resp, 256 * 1024L)
                val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                if (!resp.isSuccessful) {
                    val detail = obj?.string("error_description") ?: obj?.string("error") ?: "HTTP ${resp.code}"
                    error("Device authorization failed: $detail")
                }
                val deviceObj = obj ?: error("Device authorization returned invalid JSON.")
                deviceObj.string("error")?.let { err ->
                    val desc = deviceObj.string("error_description") ?: err
                    error("Device authorization failed: $desc")
                }
                val deviceCode = deviceObj.string("device_code")
                    ?: error("Device authorization response missing device_code.")
                val userCode = deviceObj.string("user_code")
                    ?: error("Device authorization response missing user_code.")
                val verificationUri = deviceObj.string("verification_uri")
                    ?: deviceObj.string("verification_url")
                    ?: error("Device authorization response missing verification_uri.")
                val verificationUriComplete = deviceObj.string("verification_uri_complete")
                val expiresIn = deviceObj.long("expires_in")?.takeIf { it > 0 } ?: 900L
                val interval = deviceObj.long("interval")?.takeIf { it > 0 } ?: 5L

                McpDeviceAuthStart(
                    deviceCode = deviceCode,
                    userCode = userCode,
                    verificationUri = verificationUri,
                    verificationUriComplete = verificationUriComplete,
                    expiresInSeconds = expiresIn,
                    intervalSeconds = interval,
                    metadata = metadata,
                    clientId = cleanClientId,
                    clientSecret = cleanSecret,
                    endpoint = endpointUrl,
                    serverName = serverName,
                    listing = listing,
                    existingServerId = existingServerId,
                    requestedScope = scopeStr
                )
            }
        }
    }

    /**
     * Polls RFC 8628 `token_endpoint` for `urn:ietf:params:oauth:grant-type:device_code`
     * with `authorization_pending` and `slow_down` handling matching Pi's GitHub device flow.
     */
    suspend fun pollDeviceToken(start: McpDeviceAuthStart): Result<McpOAuthTokenResult> = withContext(Dispatchers.IO) {
        try {
            val deadlineMs = clockMs() + (start.expiresInSeconds.coerceAtLeast(10L) * 1000L)
            var intervalMs = (start.intervalSeconds.coerceAtLeast(1L) * 1000L)

            while (clockMs() < deadlineMs) {
                val remaining = deadlineMs - clockMs()
                if (remaining <= 0L) break
                delay(minOf(intervalMs, remaining))

                val formBuilder = FormBody.Builder()
                    .add("grant_type", MCP_OAUTH_DEVICE_GRANT_TYPE)
                    .add("device_code", start.deviceCode)

                val reqBuilder = Request.Builder()
                    .url(MarketplaceSecurity.validateRemoteUrl(start.metadata.tokenEndpoint, requireHttps = requireHttps))
                    .header("Accept", "application/json")
                    .header("User-Agent", OAUTH_USER_AGENT)

                applyClientAuthentication(
                    reqBuilder = reqBuilder,
                    formBuilder = formBuilder,
                    clientId = start.clientId,
                    clientSecret = start.clientSecret,
                    supportedAuthMethods = start.metadata.tokenEndpointAuthMethodsSupported
                )

                val outcome = MarketplaceSecurity.executeWithSafeRedirects(
                    client,
                    reqBuilder.post(formBuilder.build()).build(),
                    requireHttps = requireHttps
                ).use { resp ->
                    val body = MarketplaceSecurity.readLimitedBody(resp, 512 * 1024L)
                    val parsed = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                    if (resp.isSuccessful && parsed != null && parsed.string("access_token") != null) {
                        DevicePollStep.Token(
                            McpOAuthTokenResult(
                                accessToken = parsed.string("access_token")!!,
                                tokenType = parsed.string("token_type") ?: "Bearer",
                                refreshToken = parsed.string("refresh_token"),
                                expiresInSeconds = parsed.long("expires_in"),
                                scope = parsed.string("scope") ?: start.requestedScope
                            )
                        )
                    } else {
                        val errCode = parsed?.string("error").orEmpty()
                        val errDesc = parsed?.string("error_description")
                        val serverInterval = parsed?.long("interval")
                        when (errCode) {
                            "authorization_pending" -> DevicePollStep.Pending
                            "slow_down" -> DevicePollStep.SlowDown(serverInterval)
                            "expired_token" -> DevicePollStep.Fail("Device authorization code expired. Please try again.")
                            "access_denied" -> DevicePollStep.Fail("Authorization declined by user.")
                            else -> {
                                val detail = errDesc ?: errCode.ifBlank { "HTTP ${resp.code}" }
                                DevicePollStep.Fail("Device sign-in failed: $detail")
                            }
                        }
                    }
                }

                when (outcome) {
                    is DevicePollStep.Token -> return@withContext Result.success(outcome.token)
                    DevicePollStep.Pending -> continue
                    is DevicePollStep.SlowDown -> {
                        val nextFromServer = outcome.intervalSeconds?.takeIf { it > 0 }?.times(1000L)
                        intervalMs = if (nextFromServer != null && nextFromServer > intervalMs) {
                            nextFromServer
                        } else {
                            intervalMs + 5_000L
                        }
                    }
                    is DevicePollStep.Fail -> return@withContext Result.failure(IllegalStateException(outcome.message))
                }
            }
            Result.failure(IllegalStateException("Device authorization timed out. Please try again."))
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private sealed interface DevicePollStep {
        data class Token(val token: McpOAuthTokenResult) : DevicePollStep
        data object Pending : DevicePollStep
        data class SlowDown(val intervalSeconds: Long?) : DevicePollStep
        data class Fail(val message: String) : DevicePollStep
    }

    suspend fun refreshAccessToken(
        tokenEndpoint: String,
        refreshToken: String,
        clientId: String,
        clientSecret: String? = null,
        resourceUrl: String? = null,
        scope: String? = null,
        tokenEndpointAuthMethodsSupported: List<String> = emptyList()
    ): Result<McpOAuthTokenResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(tokenEndpoint.isNotBlank()) { "OAuth token endpoint is missing." }
            require(refreshToken.isNotBlank()) { "OAuth refresh token is missing." }
            require(clientId.isNotBlank()) { "OAuth client ID is missing." }

            val formBuilder = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refreshToken)

            resourceUrl?.takeIf { it.isNotBlank() }?.let { formBuilder.add("resource", it) }
            scope?.takeIf { it.isNotBlank() }?.let { formBuilder.add("scope", it) }

            val reqBuilder = Request.Builder()
                .url(MarketplaceSecurity.validateRemoteUrl(tokenEndpoint, requireHttps = requireHttps))
                .header("Accept", "application/json")
                .header("User-Agent", OAUTH_USER_AGENT)

            applyClientAuthentication(
                reqBuilder = reqBuilder,
                formBuilder = formBuilder,
                clientId = clientId,
                clientSecret = clientSecret,
                supportedAuthMethods = tokenEndpointAuthMethodsSupported
            )

            MarketplaceSecurity.executeWithSafeRedirects(client, reqBuilder.post(formBuilder.build()).build(), requireHttps = requireHttps).use { resp ->
                parseTokenResponse(
                    resp = resp,
                    failurePrefix = "Token refresh failed",
                    fallbackRefreshToken = refreshToken,
                    fallbackScope = scope
                )
            }
        }
    }

    private fun parseTokenResponse(
        resp: okhttp3.Response,
        failurePrefix: String,
        fallbackRefreshToken: String? = null,
        fallbackScope: String? = null
    ): McpOAuthTokenResult {
        val body = MarketplaceSecurity.readLimitedBody(resp, 512 * 1024L)
        val parsed = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
        if (!resp.isSuccessful) {
            val errDesc = parsed?.string("error_description")
                ?: parsed?.string("error")
                ?: "HTTP ${resp.code}"
            error("$failurePrefix: $errDesc")
        }
        val tokenObj = parsed ?: error("OAuth server returned invalid JSON.")
        tokenObj.string("error")?.let { oauthErr ->
            val desc = tokenObj.string("error_description") ?: oauthErr
            error("$failurePrefix: $desc")
        }
        val accessToken = tokenObj.string("access_token")
            ?: error("OAuth token response was missing access_token.")
        return McpOAuthTokenResult(
            accessToken = accessToken,
            tokenType = tokenObj.string("token_type") ?: "Bearer",
            refreshToken = tokenObj.string("refresh_token") ?: fallbackRefreshToken,
            expiresInSeconds = tokenObj.long("expires_in"),
            scope = tokenObj.string("scope") ?: fallbackScope
        )
    }

    private fun applyClientAuthentication(
        reqBuilder: Request.Builder,
        formBuilder: FormBody.Builder,
        clientId: String,
        clientSecret: String?,
        supportedAuthMethods: List<String>
    ) {
        val secret = clientSecret?.takeIf { it.isNotBlank() }
        val supportsBasic = "client_secret_basic" in supportedAuthMethods
        val supportsPost = supportedAuthMethods.isEmpty() || "client_secret_post" in supportedAuthMethods
        val supportsNone = "none" in supportedAuthMethods

        when {
            secret != null && supportsBasic && !supportsPost -> {
                val encodedId = URLEncoder.encode(clientId, "UTF-8")
                val encodedSecret = URLEncoder.encode(secret, "UTF-8")
                val creds = "$encodedId:$encodedSecret".toByteArray(Charsets.UTF_8).toByteString().base64()
                reqBuilder.header("Authorization", "Basic $creds")
            }
            secret != null -> {
                formBuilder.add("client_id", clientId)
                formBuilder.add("client_secret", secret)
            }
            supportsNone || supportedAuthMethods.isEmpty() -> {
                formBuilder.add("client_id", clientId)
            }
            else -> {
                formBuilder.add("client_id", clientId)
            }
        }
    }

    private fun registerDynamicClient(
        registrationEndpoint: String,
        redirectUriValue: String,
        clientName: String
    ): Result<Pair<String, String?>> = runCatching {
        val safeRegUrl = MarketplaceSecurity.validateRemoteUrl(registrationEndpoint, requireHttps = requireHttps)
        val firstAttempt = executeDcr(safeRegUrl, redirectUriValue, clientName, includeRefreshTokenGrant = true)
        if (firstAttempt.isSuccess) return@runCatching firstAttempt.getOrThrow()

        val firstMsg = firstAttempt.exceptionOrNull()?.message.orEmpty()
        if (firstMsg.contains("HTTP 400") || firstMsg.contains("grant_type", ignoreCase = true)) {
            return@runCatching executeDcr(safeRegUrl, redirectUriValue, clientName, includeRefreshTokenGrant = false).getOrThrow()
        }
        throw firstAttempt.exceptionOrNull()!!
    }

    private fun executeDcr(
        safeRegUrl: String,
        redirectUriValue: String,
        clientName: String,
        includeRefreshTokenGrant: Boolean
    ): Result<Pair<String, String?>> = runCatching {
        val payload = buildJsonObject {
            put("client_name", clientName.ifBlank { "Air Code" })
            put("application_type", "native")
            put("redirect_uris", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive(redirectUriValue)) })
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

    private fun validateClientMetadataUrl(urlString: String) {
        val parsed = urlString.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid OAuth client metadata URL.")
        if (requireHttps && parsed.scheme != "https") {
            throw SecurityException("Client ID Metadata Document URL must use https://.")
        }
        if (parsed.encodedPath == "/") {
            throw IllegalArgumentException("Client ID Metadata Document URL must include a non-root path.")
        }
    }

    private fun selectResourceUrl(
        parsedEndpoint: HttpUrl,
        safeEndpoint: String,
        prmJson: JsonObject?
    ): String {
        val rawResource = prmJson?.string("resource")?.takeIf { it.isNotBlank() } ?: return safeEndpoint
        val configured = rawResource.toHttpUrlOrNull() ?: return safeEndpoint
        if (!originOf(parsedEndpoint).equals(originOf(configured), ignoreCase = true)) {
            throw SecurityException("Protected resource $rawResource does not match MCP server origin.")
        }
        val reqPath = parsedEndpoint.encodedPath.let { if (it.endsWith("/")) it else "$it/" }
        val cfgPath = configured.encodedPath.let { if (it.endsWith("/")) it else "$it/" }
        if (!reqPath.startsWith(cfgPath)) {
            throw SecurityException("Protected resource $rawResource does not match MCP server path.")
        }
        return rawResource
    }

    private fun issuersMatch(a: String, b: String): Boolean =
        a.trim().trimEnd('/').equals(b.trim().trimEnd('/'), ignoreCase = true)

    private data class JsonFetchOutcome(
        val url: String,
        val json: JsonObject? = null,
        val statusCode: Int? = null,
        val error: String? = null
    )

    private data class ProbeOutcome(
        val statusCode: Int? = null,
        val hasAuthChallenge: Boolean = false,
        val looksLikeHtml: Boolean = false
    ) {
        val isOpenSuccess: Boolean
            get() = statusCode != null && statusCode in 200..299 && !hasAuthChallenge && !looksLikeHtml
    }

    private fun probeForAuthChallenges(
        req: Request,
        baseUrl: HttpUrl,
        methodLabel: String,
        discoveredMetadataUrls: MutableList<String>,
        onScopeFound: (String) -> Unit,
        diagnostics: MutableList<String>
    ): ProbeOutcome {
        return try {
            MarketplaceSecurity.executeWithSafeRedirects(client, req, requireHttps = requireHttps).use { resp ->
                val challenges = resp.headers("WWW-Authenticate")
                var hasBearerOrResourceHint = resp.code == 401
                for (challenge in challenges) {
                    if (challenge.isBlank()) continue
                    hasBearerOrResourceHint = true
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
                        hasBearerOrResourceHint = true
                        runCatching { resolveAndValidateUrl(raw, baseUrl) }.getOrNull()?.let { safe ->
                            if (safe !in discoveredMetadataUrls) discoveredMetadataUrls.add(safe)
                        }
                    }
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val looksLikeHtml = contentType.contains("text/html") || contentType.contains("application/xhtml")
                if (discoveredMetadataUrls.isEmpty()) {
                    diagnostics.add("$methodLabel ${baseUrl.encodedPath.ifBlank { "/" }} -> HTTP ${resp.code}")
                }
                ProbeOutcome(
                    statusCode = resp.code,
                    hasAuthChallenge = hasBearerOrResourceHint,
                    looksLikeHtml = looksLikeHtml
                )
            }
        } catch (t: Throwable) {
            diagnostics.add("$methodLabel probe failed: ${MarketplaceSecurity.sanitizeThrowableMessage(t)}")
            ProbeOutcome()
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
        return bytes.toByteString().base64Url().trimEnd('=')
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return digest.toByteString().base64Url().trimEnd('=')
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.long(key: String): Long? {
        val prim = this[key] as? kotlinx.serialization.json.JsonPrimitive ?: return null
        return prim.longOrNull ?: prim.contentOrNull?.toLongOrNull()
    }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull

    private fun JsonObject.stringList(key: String): List<String> =
        (this[key] as? JsonArray)
            ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .orEmpty()

    companion object {
        private const val OAUTH_USER_AGENT = "AirCode/1.0 (Android; MCP OAuth Client)"

        fun isOAuthCallbackUri(uriString: String?): Boolean {
            if (uriString.isNullOrBlank()) return false
            val trimmed = uriString.trim()
            val schemeEnd = trimmed.indexOf("://")
            if (schemeEnd > 0) {
                val scheme = trimmed.substring(0, schemeEnd).lowercase()
                if (scheme == MCP_OAUTH_REDIRECT_SCHEME) {
                    val rest = trimmed.substring(schemeEnd + 3)
                    val pathPart = rest.substringBefore('?').substringBefore('#')
                    val host = pathPart.substringBefore('/').lowercase()
                    val path = if (pathPart.contains('/')) "/" + pathPart.substringAfter('/') else ""
                    return host == MCP_OAUTH_REDIRECT_HOST && (
                        path == MCP_OAUTH_REDIRECT_PATH ||
                            path == "$MCP_OAUTH_REDIRECT_PATH/" ||
                            SERVER_SPECIFIC_CALLBACK_REGEX.matches(path)
                        )
                }
            }
            val parsed = trimmed.toHttpUrlOrNull() ?: return false
            val isLoopbackHost = parsed.host == "127.0.0.1" || parsed.host.equals("localhost", ignoreCase = true)
            return parsed.scheme == "http" && isLoopbackHost && parsed.encodedPath.endsWith("/callback")
        }

        private val SERVER_SPECIFIC_CALLBACK_REGEX = Regex("""^/callback/[A-Za-z0-9_-]{6,32}$""")

        private val sharedOAuthClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .callTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        fun defaultOAuthClient(): OkHttpClient = sharedOAuthClient
    }
}
