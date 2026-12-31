package com.example.marketplace

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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
    val markdownContent: String
)

/**
 * Real MCP (Model Context Protocol) JSON-RPC 2.0 discovery client and SKILL.md fetcher.
 * Supports Streamable HTTP responses (both application/json and text/event-stream SSE).
 */
class McpProtocolClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun discoverTools(server: McpServerConfig): Result<McpDiscoveryResult> = withContext(Dispatchers.IO) {
        runCatching {
            when (server.transport) {
                McpTransport.STDIO -> error("Local Stdio MCP servers are launched directly by the Node agent runtime during sessions.")
                McpTransport.STREAMABLE_HTTP, McpTransport.SSE -> {
                    val endpoint = server.url.trim()
                    require(endpoint.startsWith("https://") || endpoint.startsWith("http://")) {
                        "MCP server URL must start with https:// or http://"
                    }
                    val startMs = System.currentTimeMillis()
                    var sessionId: String? = null

                    val initPayload = buildJsonObject {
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

                    val initReply = postJsonRpc(endpoint, server.headers, sessionId, initPayload)
                    sessionId = initReply.sessionId ?: sessionId
                    val initResult = initReply.json["result"] as? JsonObject
                    val initError = initReply.json["error"] as? JsonObject
                    if (initError != null) {
                        error(initError["message"]?.jsonPrimitive?.contentOrNull ?: "MCP initialize failed")
                    }

                    val serverInfoName = initResult?.get("serverInfo")?.let { it as? JsonObject }
                        ?.get("name")?.jsonPrimitive?.contentOrNull
                    val protocolVersion = initResult?.get("protocolVersion")?.jsonPrimitive?.contentOrNull

                    // Best-effort initialized notification (some servers return 202/204).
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
                        val listReply = postJsonRpc(endpoint, server.headers, sessionId, listPayload)
                        val listError = listReply.json["error"] as? JsonObject
                        if (listError != null) {
                            error(listError["message"]?.jsonPrimitive?.contentOrNull ?: "MCP tools/list failed")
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

                    McpDiscoveryResult(
                        tools = allTools,
                        serverName = serverInfoName,
                        protocolVersion = protocolVersion,
                        latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    )
                }
            }
        }
    }

    suspend fun importSkillFromUrl(rawUrl: String): Result<ImportedSkillDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = normalizeGithubRawUrl(rawUrl.trim())
            require(normalizedUrl.startsWith("https://") || normalizedUrl.startsWith("http://")) {
                "Skill URL must start with https:// or http://"
            }
            val request = Request.Builder()
                .url(normalizedUrl)
                .header("Accept", "text/markdown, text/plain, */*")
                .get()
                .build()
            val body = client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code} while downloading skill markdown")
                }
                val text = resp.body?.string().orEmpty()
                require(text.isNotBlank()) { "Downloaded skill file was empty" }
                require(text.length <= 512 * 1024) { "Skill file exceeds 512 KB limit" }
                text
            }
            parseSkillMarkdown(body, fallbackUrl = normalizedUrl)
        }
    }

    fun parseSkillMarkdown(rawMarkdown: String, fallbackUrl: String? = null): ImportedSkillDocument {
        val trimmed = rawMarkdown.trimStart()
        var parsedName: String? = null
        var parsedDesc: String? = null
        var bodyStart = rawMarkdown

        if (trimmed.startsWith("---")) {
            val lines = trimmed.lines()
            val endIndex = lines.drop(1).indexOfFirst { it.trim() == "---" }
            if (endIndex >= 0) {
                val fmLines = lines.subList(1, endIndex + 1)
                fmLines.forEach { line ->
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon).trim().lowercase()
                        val value = line.substring(colon + 1).trim().trim('"', '\'')
                        when (key) {
                            "name" -> if (value.isNotBlank()) parsedName = value
                            "description" -> if (value.isNotBlank()) parsedDesc = value
                        }
                    }
                }
                bodyStart = lines.drop(endIndex + 2).joinToString("\n").trim()
            }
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
        val summary = parsedDesc?.takeIf { it.isNotBlank() }
            ?: bodyStart.lineSequence().firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.take(160)
            ?: "Custom agent skill imported into Air Code"

        val normalizedMarkdown = buildSkillMarkdown(slug = slug, description = summary, body = bodyStart.ifBlank { rawMarkdown })
        return ImportedSkillDocument(
            slug = slug,
            name = displayName,
            summary = summary,
            markdownContent = normalizedMarkdown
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
        val safeDesc = description.replace("\n", " ").trim().take(1000)
            .ifBlank { "Custom agent skill for $safeSlug" }
        val cleanBody = body.trim()
        return "---\nname: $safeSlug\ndescription: $safeDesc\n---\n\n$cleanBody\n"
    }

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

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val nextSessionId = resp.header("Mcp-Session-Id") ?: resp.header("mcp-session-id")
            val contentType = resp.header("Content-Type").orEmpty().lowercase()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val snippet = body.take(240).ifBlank { resp.message }
                error("HTTP ${resp.code}: $snippet")
            }
            val parsed = if (contentType.contains("text/event-stream") || body.trimStart().startsWith("event:") || body.trimStart().startsWith("data:")) {
                parseSseJsonRpc(body)
            } else {
                runCatching { json.parseToJsonElement(body).jsonObject }
                    .getOrElse { error("Expected JSON-RPC response from MCP server") }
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
        client.newCall(reqBuilder.build()).execute().close()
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
}
