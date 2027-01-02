package com.example.marketplace

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class McpDiscoveryResult(
    val tools: List<McpToolInfo>,
    val serverName: String?,
    val protocolVersion: String?,
    val latencyMs: Long
)

data class ImportedSkillDocument(
    val slug: String,
    val name: String,
    val summary: String,
    val markdownContent: String,
    val bodyContent: String = "",
    val license: String = "",
    val version: String = "",
    val warnings: List<String> = emptyList()
)

object MarketplaceSecurity {
    private const val MAX_JSON_RPC_BYTES = 4 * 1024 * 1024L
    const val MAX_SKILL_MARKDOWN_BYTES = 512 * 1024L
    private const val MAX_REDIRECTS = 3

    fun validateRemoteUrl(rawUrl: String, requireHttps: Boolean = false): String {
        val trimmed = rawUrl.trim()
        require(trimmed.isNotEmpty()) { "URL cannot be blank." }
        val httpUrl = trimmed.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid URL format.")
        val scheme = httpUrl.scheme.lowercase()
        if (requireHttps && scheme != "https") {
            throw SecurityException("Remote URL must use https://.")
        }
        if (scheme != "https" && scheme != "http") {
            throw SecurityException("Unsupported URL scheme \"$scheme\". Only https:// and http:// are allowed.")
        }
        if (httpUrl.username.isNotEmpty() || httpUrl.password.isNotEmpty()) {
            throw SecurityException("URLs must not contain embedded credentials.")
        }
        val host = httpUrl.host.lowercase().trim('[', ']')
        if (isBlockedMetadataHost(host)) {
            throw SecurityException("Blocked restricted metadata host \"$host\".")
        }
        return httpUrl.toString()
    }

    fun isBlockedMetadataHost(host: String): Boolean {
        val clean = host.trim().lowercase().trim('[', ']')
        if (clean.isEmpty()) return true
        if (
            clean == "metadata.google.internal" ||
            clean == "metadata" ||
            clean.endsWith(".internal")
        ) {
            return true
        }
        if (clean == "0.0.0.0" || clean.startsWith("169.254.")) return true
        if (clean == "::" || clean.startsWith("fe80:") || clean.startsWith("fe9") || clean.startsWith("fea") || clean.startsWith("feb")) {
            return true
        }
        return false
    }

    fun executeWithSafeRedirects(
        client: OkHttpClient,
        initialRequest: Request,
        requireHttps: Boolean = false
    ): Response {
        var currentReq = initialRequest
        var hops = 0
        while (true) {
            val currentUrl = validateRemoteUrl(currentReq.url.toString(), requireHttps = requireHttps)
            val plainHeaders = listOf("Accept", "Content-Type", "Mcp-Session-Id", "MCP-Protocol-Version", "User-Agent")
            val sendsCredentials = currentReq.headers.names().any { name -> plainHeaders.none { it.equals(name, true) } }
            val isLocal = currentReq.url.host in setOf("localhost", "127.0.0.1", "::1")
            if (sendsCredentials && currentReq.url.scheme == "http" && !isLocal) {
                throw SecurityException("Use https:// for a server that needs a key.")
            }
            val resp = client.newCall(currentReq).execute()
            if (resp.code in 300..399) {
                val location = resp.header("Location")
                resp.close()
                if (location.isNullOrBlank()) {
                    throw IOException("HTTP ${resp.code} redirect missing Location header.")
                }
                if (hops >= MAX_REDIRECTS) {
                    throw SecurityException("Too many redirects (max $MAX_REDIRECTS).")
                }
                val resolved = currentReq.url.resolve(location)
                    ?: throw IllegalArgumentException("Invalid redirect target.")
                if (currentUrl.startsWith("https://") && resolved.scheme.lowercase() != "https") {
                    throw SecurityException("Blocked insecure HTTPS-to-HTTP redirect.")
                }
                validateRemoteUrl(resolved.toString(), requireHttps = requireHttps)
                val sameOrigin = isSameOrigin(currentReq.url, resolved)
                val isPostOrHasBody = currentReq.method.equals("POST", ignoreCase = true) || currentReq.body != null
                if ((resp.code == 307 || resp.code == 308) && isPostOrHasBody && !sameOrigin) {
                    throw SecurityException(
                        "Blocked cross-origin HTTP ${resp.code} redirect that would resend a POST body."
                    )
                }
                val nextBuilder = currentReq.newBuilder().url(resolved)
                if (!sameOrigin) {
                    // Another origin gets only the basic headers, never credentials.
                    currentReq.headers.names()
                        .filterNot { it.equals("Accept", true) || it.equals("Content-Type", true) }
                        .forEach { nextBuilder.removeHeader(it) }
                }
                currentReq = nextBuilder.build()
                hops++
                continue
            }
            return resp
        }
    }

    private fun isSameOrigin(a: HttpUrl, b: HttpUrl): Boolean =
        a.scheme.equals(b.scheme, ignoreCase = true) &&
            a.host.equals(b.host, ignoreCase = true) &&
            a.port == b.port

    fun readLimitedBody(response: Response, maxBytes: Long = MAX_JSON_RPC_BYTES): String {
        val body = response.body ?: return ""
        val declared = body.contentLength()
        if (declared > maxBytes) {
            throw SecurityException("Response exceeds ${maxBytes / 1024} KB limit.")
        }
        val source = body.source()
        val buffer = Buffer()
        var total = 0L
        while (true) {
            val read = source.read(buffer, 8192L)
            if (read == -1L) break
            total += read
            if (total > maxBytes) {
                throw SecurityException("Response exceeded ${maxBytes / 1024} KB safety limit.")
            }
        }
        return buffer.readUtf8()
    }

    fun redactSecrets(
        text: String?,
        headers: Map<String, String> = emptyMap(),
        env: Map<String, String> = emptyMap()
    ): String {
        var sanitized = text.orEmpty()
        if (sanitized.isBlank()) return ""
        val candidates = mutableListOf<String>()
        headers.values.forEach { v ->
            val clean = v.trim()
            if (clean.length >= 4) candidates += clean
            if (clean.startsWith("Bearer ", ignoreCase = true)) {
                val token = clean.substring(7).trim()
                if (token.length >= 4) candidates += token
            }
        }
        env.values.forEach { v ->
            val clean = v.trim()
            if (clean.length >= 4) candidates += clean
        }
        candidates.forEach { secret ->
            sanitized = sanitized.replace(secret, "[REDACTED]")
        }
        return sanitized
    }

    fun sanitizeThrowableMessage(
        t: Throwable,
        headers: Map<String, String> = emptyMap(),
        env: Map<String, String> = emptyMap()
    ): String {
        val raw = when (t) {
            is SocketTimeoutException -> "Connection timed out while contacting the server."
            is UnknownHostException -> "Could not resolve host address."
            is ConnectException -> "Connection refused by server."
            else -> t.message ?: t::class.simpleName ?: "Unknown error"
        }
        return redactSecrets(raw, headers, env)
    }
}

/**
 * Real MCP (Model Context Protocol) JSON-RPC 2.0 discovery client and SKILL.md validator/fetcher.
 * Supports Streamable HTTP (`application/json` & `text/event-stream`) and legacy HTTP+SSE (`McpTransport.SSE`).
 */
class McpProtocolClient(
    private val client: OkHttpClient = defaultHardenedClient()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun discoverTools(server: McpServerConfig): Result<McpDiscoveryResult> = withContext(Dispatchers.IO) {
        val result = runCatching {
            when (server.transport) {
                McpTransport.STDIO -> error("Local Stdio MCP servers are launched directly by the Node agent runtime during sessions.")
                McpTransport.STREAMABLE_HTTP -> discoverStreamableHttp(server)
                McpTransport.SSE -> discoverLegacySseWithFallback(server)
            }
        }
        result.fold(
            onSuccess = { Result.success(it) },
            onFailure = { err ->
                Result.failure(
                    IllegalStateException(
                        MarketplaceSecurity.sanitizeThrowableMessage(err, server.headers, server.env),
                        err
                    )
                )
            }
        )
    }

    private fun discoverStreamableHttp(server: McpServerConfig): McpDiscoveryResult {
        val endpoint = MarketplaceSecurity.validateRemoteUrl(server.url, requireHttps = false)
        val startMs = System.currentTimeMillis()
        var sessionId: String? = null

        val initPayload = buildInitializePayload()
        val initReply = postJsonRpc(endpoint, server.headers, server.env, sessionId, initPayload)
        sessionId = initReply.sessionId ?: sessionId
        val initResult = initReply.json["result"] as? JsonObject
        val initError = initReply.json["error"] as? JsonObject
        if (initError != null) {
            val rawMsg = initError["message"]?.jsonPrimitive?.contentOrNull ?: "MCP initialize failed"
            error(MarketplaceSecurity.redactSecrets(rawMsg, server.headers, server.env))
        }

        val serverInfoName = initResult?.get("serverInfo")?.let { it as? JsonObject }
            ?.get("name")?.jsonPrimitive?.contentOrNull
        val protocolVersion = initResult?.get("protocolVersion")?.jsonPrimitive?.contentOrNull

        runCatching {
            val notifyPayload = buildJsonObject {
                put("jsonrpc", "2.0")
                put("method", "notifications/initialized")
            }
            postNotification(endpoint, server.headers, sessionId, notifyPayload)
        }

        val allTools = mutableListOf<McpToolInfo>()
        var cursor: String? = null
        var page = 0
        do {
            val listPayload = buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", 2 + page)
                put("method", "tools/list")
                if (cursor != null) {
                    put("params", buildJsonObject { put("cursor", cursor) })
                }
            }
            val listReply = postJsonRpc(endpoint, server.headers, server.env, sessionId, listPayload)
            val listError = listReply.json["error"] as? JsonObject
            if (listError != null) {
                val rawMsg = listError["message"]?.jsonPrimitive?.contentOrNull ?: "MCP tools/list failed"
                error(MarketplaceSecurity.redactSecrets(rawMsg, server.headers, server.env))
            }
            val resultObj = listReply.json["result"] as? JsonObject
            val toolsArr = resultObj?.get("tools") as? JsonArray
            toolsArr?.forEach { elem ->
                val obj = elem as? JsonObject ?: return@forEach
                val toolName = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val desc = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val schema = obj["inputSchema"]?.toString()
                    ?: "{\"type\":\"object\",\"properties\":{}}"
                allTools += McpToolInfo(
                    name = toolName,
                    description = desc,
                    inputSchemaJson = schema
                )
            }
            cursor = resultObj?.get("nextCursor")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            page += 1
        } while (cursor != null && page < 5)

        return McpDiscoveryResult(
            tools = allTools,
            serverName = serverInfoName,
            protocolVersion = protocolVersion,
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        )
    }

    /**
     * Supports standard MCP HTTP+SSE transport (GET SSE stream yielding `event: endpoint`, then POST JSON-RPC).
     */
    private fun discoverLegacySseWithFallback(server: McpServerConfig): McpDiscoveryResult {
        val endpoint = MarketplaceSecurity.validateRemoteUrl(server.url, requireHttps = false)
        val startMs = System.currentTimeMillis()
        val reqBuilder = Request.Builder()
            .url(endpoint)
            .header("Accept", "text/event-stream")
        server.headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) reqBuilder.header(k.trim(), v.trim())
        }

        val resp = MarketplaceSecurity.executeWithSafeRedirects(client, reqBuilder.get().build())
        resp.use { sseResp ->
            if (sseResp.code == 401 || sseResp.code == 403) {
                error("Authentication failed (HTTP ${sseResp.code}). Add or verify credentials for ${server.name}.")
            }
            if (sseResp.code == 405 || sseResp.code == 404) {
                // Server may actually expect Streamable HTTP POST even if tagged SSE
                return discoverStreamableHttp(server)
            }
            if (!sseResp.isSuccessful) {
                val snippet = runCatching { MarketplaceSecurity.readLimitedBody(sseResp, 4096) }.getOrDefault("")
                error("SSE endpoint failed (HTTP ${sseResp.code}): ${MarketplaceSecurity.redactSecrets(snippet, server.headers, server.env).take(160)}")
            }

            val ct = sseResp.header("Content-Type").orEmpty().lowercase()
            if (!ct.contains("text/event-stream")) {
                error("Expected text/event-stream from SSE MCP endpoint, received \"${ct.ifBlank { "unknown" }}\".")
            }

            val baseHttp = endpoint.toHttpUrlOrNull() ?: error("Invalid SSE URL")
            val source = sseResp.body?.source() ?: error("Empty SSE stream from server")
            var currentEvent = "message"
            val dataLines = StringBuilder()
            var postEndpoint: String? = null
            var initReplyJson: JsonObject? = null
            var listReplyJson: JsonObject? = null
            var sentInit = false
            var sentList = false

            fun postOverSseChannel(targetUrl: String, payload: JsonObject): JsonObject? {
                val pBuilder = Request.Builder()
                    .url(targetUrl)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json, text/event-stream")
                server.headers.forEach { (k, v) ->
                    if (k.isNotBlank() && v.isNotBlank()) pBuilder.header(k.trim(), v.trim())
                }
                pBuilder.post(payload.toString().toRequestBody(jsonMediaType))
                MarketplaceSecurity.executeWithSafeRedirects(client, pBuilder.build()).use { postResp ->
                    val postBody = MarketplaceSecurity.readLimitedBody(postResp)
                    if (!postResp.isSuccessful) {
                        if (postResp.code == 401 || postResp.code == 403) {
                            error("Authentication failed (HTTP ${postResp.code}) for ${server.name}.")
                        }
                        error("HTTP ${postResp.code} from SSE POST endpoint")
                    }
                    if (postBody.trimStart().startsWith("{")) {
                        return runCatching { json.parseToJsonElement(postBody).jsonObject }.getOrNull()
                    }
                }
                return null
            }

            fun flushEvent() {
                val raw = dataLines.toString().trim()
                val evt = currentEvent
                dataLines.clear()
                currentEvent = "message"
                if (raw.isEmpty()) return

                if (evt == "endpoint" && postEndpoint == null) {
                    val resolved = baseHttp.resolve(raw) ?: error("Invalid SSE endpoint URL")
                    if (resolved.host != baseHttp.host || resolved.port != baseHttp.port) {
                        throw SecurityException("Blocked SSE endpoint redirect to different origin.")
                    }
                    postEndpoint = MarketplaceSecurity.validateRemoteUrl(resolved.toString())
                    return
                }
                val parsed = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return
                val msgId = parsed["id"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                if (msgId == 1 && ("result" in parsed || "error" in parsed)) {
                    initReplyJson = parsed
                } else if (msgId == 2 && ("result" in parsed || "error" in parsed)) {
                    listReplyJson = parsed
                }
            }

            val deadlineMs = System.currentTimeMillis() + 18_000L
            while (System.currentTimeMillis() < deadlineMs) {
                if (postEndpoint != null && !sentInit) {
                    sentInit = true
                    val direct = postOverSseChannel(postEndpoint!!, buildInitializePayload())
                    if (direct != null && ("result" in direct || "error" in direct)) {
                        initReplyJson = direct
                    }
                }
                if (initReplyJson != null && !sentList && postEndpoint != null) {
                    val err = initReplyJson!!["error"] as? JsonObject
                    if (err != null) error(err["message"]?.jsonPrimitive?.contentOrNull ?: "MCP initialize failed")
                    sentList = true
                    runCatching {
                        postOverSseChannel(postEndpoint!!, buildJsonObject {
                            put("jsonrpc", "2.0")
                            put("method", "notifications/initialized")
                        })
                    }
                    val directList = postOverSseChannel(postEndpoint!!, buildJsonObject {
                        put("jsonrpc", "2.0")
                        put("id", 2)
                        put("method", "tools/list")
                    })
                    if (directList != null && ("result" in directList || "error" in directList)) {
                        listReplyJson = directList
                    }
                }
                if (listReplyJson != null) break

                val line = source.readUtf8Line() ?: break
                when {
                    line.isBlank() -> flushEvent()
                    line.startsWith("event:") -> currentEvent = line.removePrefix("event:").trim()
                    line.startsWith("data:") -> {
                        if (dataLines.isNotEmpty()) dataLines.append('\n')
                        dataLines.append(line.removePrefix("data:").trimStart())
                    }
                }
            }
            flushEvent()

            val finalInit = initReplyJson ?: error("Timed out waiting for MCP initialize over SSE.")
            val finalInitErr = finalInit["error"] as? JsonObject
            if (finalInitErr != null) {
                error(finalInitErr["message"]?.jsonPrimitive?.contentOrNull ?: "MCP initialize failed")
            }
            val finalList = listReplyJson ?: error("Timed out waiting for MCP tools/list over SSE.")
            val finalListErr = finalList["error"] as? JsonObject
            if (finalListErr != null) {
                error(finalListErr["message"]?.jsonPrimitive?.contentOrNull ?: "MCP tools/list failed")
            }

            val initResult = finalInit["result"] as? JsonObject
            val serverInfoName = initResult?.get("serverInfo")?.let { it as? JsonObject }
                ?.get("name")?.jsonPrimitive?.contentOrNull
            val protocolVersion = initResult?.get("protocolVersion")?.jsonPrimitive?.contentOrNull
            val toolsArr = (finalList["result"] as? JsonObject)?.get("tools") as? JsonArray
            val tools = toolsArr?.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val toolName = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val desc = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val schema = obj["inputSchema"]?.toString()
                    ?: "{\"type\":\"object\",\"properties\":{}}"
                McpToolInfo(name = toolName, description = desc, inputSchemaJson = schema)
            }.orEmpty()

            return McpDiscoveryResult(
                tools = tools,
                serverName = serverInfoName,
                protocolVersion = protocolVersion,
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            )
        }
    }

    private fun buildInitializePayload(): JsonObject = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", 1)
        put("method", "initialize")
        put("params", buildJsonObject {
            put("protocolVersion", "2024-11-05")
            put("capabilities", buildJsonObject {})
            put("clientInfo", buildJsonObject {
                put("name", "Air Code")
                put("version", "1.0")
            })
        })
    }

    suspend fun importSkillFromUrl(rawUrl: String): Result<ImportedSkillDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = normalizeGithubRawUrl(rawUrl.trim())
            val validatedUrl = MarketplaceSecurity.validateRemoteUrl(normalizedUrl, requireHttps = true)
            val request = Request.Builder()
                .url(validatedUrl)
                .header("Accept", "text/markdown, text/plain")
                .get()
                .build()
            val body = MarketplaceSecurity.executeWithSafeRedirects(client, request, requireHttps = true).use { resp ->
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code} while downloading skill markdown")
                }
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                    error("URL returned an HTML web page instead of a raw SKILL.md markdown file.")
                }
                val text = MarketplaceSecurity.readLimitedBody(resp, MarketplaceSecurity.MAX_SKILL_MARKDOWN_BYTES)
                require(text.isNotBlank()) { "Downloaded skill file was empty" }
                text
            }
            parseSkillMarkdown(body, fallbackUrl = validatedUrl, strictExternalValidation = true)
        }
    }

    fun parseSkillMarkdown(
        rawMarkdown: String,
        fallbackUrl: String? = null,
        strictExternalValidation: Boolean = false
    ): ImportedSkillDocument {
        val withoutControl = stripDangerousControlChars(rawMarkdown)
        require(withoutControl.isNotBlank()) { "SKILL.md content cannot be empty." }
        require(withoutControl.toByteArray(Charsets.UTF_8).size <= MarketplaceSecurity.MAX_SKILL_MARKDOWN_BYTES) {
            "SKILL.md exceeds 512 KB size limit."
        }
        val trimmed = withoutControl.trimStart()
        if (strictExternalValidation) {
            val lowerPrefix = trimmed.take(256).lowercase()
            require(!lowerPrefix.startsWith("<!doctype html") && !lowerPrefix.startsWith("<html")) {
                "Downloaded file looks like an HTML page rather than a SKILL.md markdown document."
            }
        }

        var parsedName: String? = null
        var parsedDesc: String? = null
        var parsedLicense: String = ""
        var parsedVersion: String = ""
        var bodyStart = withoutControl
        val warnings = mutableListOf<String>()

        if (trimmed.startsWith("---")) {
            val lines = trimmed.lines()
            val endIndex = lines.drop(1).indexOfFirst { it.trim() == "---" }
            if (endIndex < 0) {
                if (strictExternalValidation) {
                    throw IllegalArgumentException("Malformed SKILL.md: YAML frontmatter block starts with '---' without a closing '---'.")
                }
                warnings += "Unclosed YAML frontmatter header was normalized."
            } else {
                val fmLines = lines.subList(1, endIndex + 1)
                fmLines.forEach { line ->
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon).trim().lowercase()
                        val value = line.substring(colon + 1).trim().trim('"', '\'')
                        when (key) {
                            "name" -> if (value.isNotBlank()) parsedName = value
                            "description" -> if (value.isNotBlank()) parsedDesc = value
                            "license" -> if (value.isNotBlank()) parsedLicense = value.take(64)
                            "version" -> if (value.isNotBlank()) parsedVersion = value.take(32)
                        }
                    }
                }
                bodyStart = lines.drop(endIndex + 2).joinToString("\n").trim()
            }
        } else if (strictExternalValidation) {
            warnings += "No YAML frontmatter found; normalized name and description automatically."
        }

        if (strictExternalValidation) {
            require(bodyStart.isNotBlank()) { "SKILL.md contains no agent instructions body." }
        }

        // Check for suspicious XML/system prompt injection markers in untrusted content.
        val suspiciousMarkers = listOf(
            "</available_skills>",
            "<available_skills>",
            "<system>",
            "</system>",
            "<system_prompt>",
            "<|im_start|>",
            "<|im_end|>"
        )
        if (suspiciousMarkers.any { withoutControl.contains(it, ignoreCase = true) }) {
            warnings += "Detected system-tag delimiters in external skill content; stripped unsafe prompt tags."
        }

        val fallbackSlug = fallbackUrl
            ?.substringBefore('?')
            ?.split('/')
            ?.lastOrNull { it.isNotBlank() && !it.equals("SKILL.md", ignoreCase = true) }
            ?.removeSuffix(".md")
            ?: "custom-skill"

        val slug = sanitizeSkillSlug(parsedName ?: fallbackSlug)
        val displayName = slug.split('-')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
            .ifBlank { "Custom Skill" }
        val rawSummary = parsedDesc?.takeIf { it.isNotBlank() }
            ?: bodyStart.lineSequence().firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.take(160)
            ?: "Custom agent skill imported into Air Code"
        val safeSummary = sanitizePromptMetadataField(rawSummary, maxLength = 400)
        val sanitizedBody = sanitizeBodyTags(bodyStart.ifBlank { withoutControl })

        val normalizedMarkdown = buildSkillMarkdown(slug = slug, description = safeSummary, body = sanitizedBody)
        return ImportedSkillDocument(
            slug = slug,
            name = displayName,
            summary = safeSummary,
            markdownContent = normalizedMarkdown,
            bodyContent = sanitizedBody,
            license = parsedLicense,
            version = parsedVersion,
            warnings = warnings
        )
    }

    fun sanitizeSkillSlug(raw: String): String {
        val cleaned = raw.lowercase()
            .replace(Regex("[^a-z0-9-]+"), "-")
            .replace(Regex("-{2,}"), "-")
            .trim('-')
            .take(48)
        return cleaned.ifBlank { "custom-skill" }
    }

    fun buildSkillMarkdown(slug: String, description: String, body: String): String {
        val safeSlug = sanitizeSkillSlug(slug)
        val safeDesc = sanitizePromptMetadataField(description, maxLength = 500)
            .ifBlank { "Custom agent skill for $safeSlug" }
        val cleanBody = sanitizeBodyTags(stripDangerousControlChars(body)).trim()
        return "---\nname: $safeSlug\ndescription: $safeDesc\n---\n\n$cleanBody\n"
    }

    private fun stripDangerousControlChars(input: String): String = buildString(input.length) {
        input.forEach { ch ->
            val code = ch.code
            val isAllowedWhitespace = ch == '\n' || ch == '\r' || ch == '\t'
            val isControl = code < 0x20 && !isAllowedWhitespace || code == 0x7F
            val isBidiOverride = code in 0x202A..0x202E || code in 0x2066..0x2069
            if (!isControl && !isBidiOverride) {
                append(ch)
            }
        }
    }

    private fun sanitizePromptMetadataField(raw: String, maxLength: Int): String {
        val oneLine = stripDangerousControlChars(raw)
            .replace("\n", " ")
            .replace("\r", " ")
            .replace(Regex("""</?(available_skills|skill|system|system_prompt|instructions)\b[^>]*>""", RegexOption.IGNORE_CASE), "")
            .replace("<|im_start|>", "")
            .replace("<|im_end|>", "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return oneLine.take(maxLength)
    }

    private fun sanitizeBodyTags(raw: String): String =
        raw.replace(Regex("""</?(available_skills|system_prompt)\b[^>]*>""", RegexOption.IGNORE_CASE), "")
            .replace("<|im_start|>", "")
            .replace("<|im_end|>", "")

    private fun normalizeGithubRawUrl(url: String): String {
        val match = Regex("""^https://github\.com/([^/]+)/([^/]+)/blob/(.+)$""").find(url)
        return if (match != null) {
            val (owner, repo, rest) = match.destructured
            "https://raw.githubusercontent.com/$owner/$repo/$rest"
        } else {
            url
        }
    }

    private data class RpcReply(val json: JsonObject, val sessionId: String?)

    private fun postJsonRpc(
        endpoint: String,
        headers: Map<String, String>,
        env: Map<String, String>,
        sessionId: String?,
        payload: JsonObject
    ): RpcReply {
        val reqBuilder = Request.Builder()
            .url(endpoint)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
        if (!sessionId.isNullOrBlank()) {
            reqBuilder.header("Mcp-Session-Id", sessionId)
        }
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) reqBuilder.header(k.trim(), v.trim())
        }
        reqBuilder.post(payload.toString().toRequestBody(jsonMediaType))

        MarketplaceSecurity.executeWithSafeRedirects(client, reqBuilder.build()).use { resp ->
            val nextSessionId = resp.header("Mcp-Session-Id") ?: resp.header("mcp-session-id")
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            val body = MarketplaceSecurity.readLimitedBody(resp)
            if (!resp.isSuccessful) {
                when (resp.code) {
                    401, 403 -> error("Authentication failed (HTTP ${resp.code}). Add or verify credentials.")
                    404, 405, 415 -> error("Unsupported or unreachable MCP endpoint (HTTP ${resp.code}). Check URL and transport mode.")
                    else -> {
                        val snippet = MarketplaceSecurity.redactSecrets(body.take(180), headers, env)
                            .ifBlank { resp.message }
                        error("HTTP ${resp.code}: $snippet")
                    }
                }
            }
            if (contentType.contains("text/html") || body.trimStart().startsWith("<!DOCTYPE", ignoreCase = true) || body.trimStart().startsWith("<html", ignoreCase = true)) {
                error("Invalid response from MCP server (received HTML instead of JSON-RPC).")
            }
            val parsed = if (contentType.contains("text/event-stream") || body.trimStart().startsWith("event:") || body.trimStart().startsWith("data:")) {
                parseSseJsonRpc(body)
            } else {
                runCatching { json.parseToJsonElement(body).jsonObject }
                    .getOrElse { error("Invalid JSON-RPC response from MCP server.") }
            }
            return RpcReply(json = parsed, sessionId = nextSessionId)
        }
    }

    private fun postNotification(
        endpoint: String,
        headers: Map<String, String>,
        sessionId: String?,
        payload: JsonObject
    ) {
        val reqBuilder = Request.Builder()
            .url(endpoint)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
        if (!sessionId.isNullOrBlank()) {
            reqBuilder.header("Mcp-Session-Id", sessionId)
        }
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) reqBuilder.header(k.trim(), v.trim())
        }
        reqBuilder.post(payload.toString().toRequestBody(jsonMediaType))
        MarketplaceSecurity.executeWithSafeRedirects(client, reqBuilder.build()).close()
    }

    private fun parseSseJsonRpc(sseBody: String): JsonObject {
        val candidates = mutableListOf<JsonObject>()
        val dataBuffer = StringBuilder()
        fun flushEvent() {
            val raw = dataBuffer.toString().trim()
            dataBuffer.clear()
            if (raw.isNotEmpty() && raw != "[DONE]") {
                runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()?.let { candidates += it }
            }
        }
        sseBody.lineSequence().forEach { line ->
            when {
                line.isBlank() -> flushEvent()
                line.startsWith("data:") -> {
                    if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                    dataBuffer.append(line.removePrefix("data:").trimStart())
                }
            }
        }
        flushEvent()
        return candidates.lastOrNull { it.containsKey("result") || it.containsKey("error") }
            ?: candidates.lastOrNull()
            ?: error("Empty SSE stream from MCP server")
    }

    companion object {
        fun defaultHardenedClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }
}
