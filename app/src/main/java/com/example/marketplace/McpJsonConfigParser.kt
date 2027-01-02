package com.example.marketplace

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

data class ParsedMcpJsonEntry(
    val name: String,
    val transport: McpTransport,
    val url: String = "",
    val command: String = "",
    val args: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val env: Map<String, String> = emptyMap(),
    val oauthClientId: String = "",
    val oauthScope: String = ""
)

/**
 * Parses Pi / Claude / Cursor `mcp.json` configuration snippets into Air Code fields.
 * Never persists anything directly; extracted headers/secrets continue through Android Keystore.
 */
object McpJsonConfigParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(rawJson: String): Result<ParsedMcpJsonEntry> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Paste a Pi or standard mcp.json configuration snippet." }
        val root = json.parseToJsonElement(trimmed) as? JsonObject
            ?: throw IllegalArgumentException("Expected a JSON object.")

        val serversObj = (root["mcpServers"] as? JsonObject) ?: (root["servers"] as? JsonObject)
        val (entryName, serverObj) = if (serversObj != null && serversObj.isNotEmpty()) {
            val firstKey = serversObj.keys.first()
            val obj = serversObj[firstKey] as? JsonObject
                ?: throw IllegalArgumentException("Server entry \"$firstKey\" must be a JSON object.")
            firstKey to obj
        } else {
            val explicitName = serverNameFromObject(root)
            explicitName to root
        }

        val url = serverObj.string("url").orEmpty().trim()
        val command = serverObj.string("command").orEmpty().trim()
        val typeHint = serverObj.string("type")?.lowercase()?.trim()

        val transport = when {
            command.isNotEmpty() && url.isEmpty() -> McpTransport.STDIO
            typeHint == "stdio" -> McpTransport.STDIO
            typeHint == "sse" -> McpTransport.SSE
            typeHint == "http" || typeHint == "streamable-http" || typeHint == "streamable_http" -> McpTransport.STREAMABLE_HTTP
            url.endsWith("/sse", ignoreCase = true) -> McpTransport.SSE
            url.isNotEmpty() -> McpTransport.STREAMABLE_HTTP
            else -> throw IllegalArgumentException("MCP JSON entry must define either \"url\" or \"command\".")
        }

        val args = (serverObj["args"] as? JsonArray)
            ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotEmpty() } }
            .orEmpty()

        val headers = parseStringMap(serverObj["headers"] as? JsonObject)
        val env = parseStringMap(serverObj["env"] as? JsonObject)

        val oauthObj = serverObj["oauth"] as? JsonObject
        val clientId = oauthObj?.string("clientId").orEmpty()
        val scope = oauthObj?.string("scope").orEmpty()

        ParsedMcpJsonEntry(
            name = entryName.ifBlank { deriveDefaultName(url, command) },
            transport = transport,
            url = url,
            command = command,
            args = args,
            headers = headers,
            env = env,
            oauthClientId = clientId,
            oauthScope = scope
        )
    }

    private fun serverNameFromObject(obj: JsonObject): String =
        obj.string("name") ?: obj.string("id") ?: ""

    private fun deriveDefaultName(url: String, command: String): String {
        if (url.isNotBlank()) {
            val host = url.substringAfter("://").substringBefore('/').substringBefore(':')
            if (host.isNotBlank()) return host
        }
        if (command.isNotBlank()) return command.substringAfterLast('/')
        return "Custom MCP"
    }

    private fun parseStringMap(obj: JsonObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        return buildMap {
            obj.forEach { (k, v) ->
                val value = (v as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                if (k.isNotBlank() && !value.isNullOrBlank()) {
                    put(k.trim(), value.trim())
                }
            }
        }
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}
