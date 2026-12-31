package com.example.marketplace

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class RemoteMcpListing(
    val id: String,
    val name: String,
    val description: String,
    val endpoint: String,
    val transport: McpTransport,
    val sourceUrl: String
)

data class RemoteSkillListing(
    val id: String,
    val name: String,
    val description: String,
    val source: String,
    val installs: Int,
    val pageUrl: String
)

/**
 * Read-only discovery adapters for the public MCP Registry and skills.sh.
 * Discovery never installs or executes remote code by itself.
 */
class MarketplaceDiscoveryClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun searchMcp(query: String): Result<List<RemoteMcpListing>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            require(clean.length >= 3) { "Enter at least 3 characters to search the MCP Registry." }
            val url = "https://registry.modelcontextprotocol.io/v0.1/servers?search=${encode(clean)}&version=latest&limit=30"
            val root = getJson(url)
            val records = root["servers"]?.jsonArray ?: JsonArray(emptyList())
            records.mapNotNull { element ->
                val wrapper = element as? JsonObject ?: return@mapNotNull null
                val server = wrapper["server"] as? JsonObject ?: wrapper
                val name = server.string("name") ?: return@mapNotNull null
                val description = server.string("description").orEmpty()
                val remotes = server["remotes"] as? JsonArray ?: JsonArray(emptyList())
                val remote = remotes.firstNotNullOfOrNull { item ->
                    val obj = item as? JsonObject ?: return@firstNotNullOfOrNull null
                    val type = obj.string("type").orEmpty().lowercase()
                    val endpoint = obj.string("url")?.takeIf { it.startsWith("https://") } ?: return@firstNotNullOfOrNull null
                    val transport = when (type) {
                        "streamable-http", "streamable_http" -> McpTransport.STREAMABLE_HTTP
                        else -> return@firstNotNullOfOrNull null
                    }
                    endpoint to transport
                } ?: return@mapNotNull null
                val id = server.string("name") ?: name
                RemoteMcpListing(
                    id = id,
                    name = name,
                    description = description.ifBlank { "MCP server listed in the official registry." },
                    endpoint = remote.first,
                    transport = remote.second,
                    sourceUrl = "https://registry.modelcontextprotocol.io"
                )
            }.distinctBy { it.id }
        }
    }

    suspend fun searchSkills(query: String, owner: String? = null): Result<List<RemoteSkillListing>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            require(clean.length >= 2) { "Enter at least 2 characters to search skills." }
            val ownerFilter = owner?.takeIf { it.isNotBlank() }?.let { "&owner=${encode(it)}" }.orEmpty()
            val root = getJson("https://skills.sh/api/v1/skills/search?q=${encode(clean)}&limit=30$ownerFilter")
            val records = root["data"]?.jsonArray ?: JsonArray(emptyList())
            records.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val id = obj.string("id") ?: return@mapNotNull null
                val name = obj.string("name") ?: obj.string("slug") ?: return@mapNotNull null
                RemoteSkillListing(
                    id = id,
                    name = name,
                    description = obj.string("description").orEmpty(),
                    source = obj.string("source") ?: "Community",
                    installs = obj.int("installs") ?: 0,
                    pageUrl = obj.string("url") ?: "https://skills.sh/$id"
                )
            }.distinctBy { it.id }
        }
    }

    suspend fun searchAnthropicSkills(query: String): Result<List<RemoteSkillListing>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            require(clean.length >= 2) { "Enter at least 2 characters to search skills." }
            val root = getJson("https://api.github.com/repos/anthropics/skills/git/trees/main?recursive=1")
            val paths = root["tree"]?.jsonArray ?: JsonArray(emptyList())
            paths.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val path = obj.string("path") ?: return@mapNotNull null
                if (!path.startsWith("skills/") || !path.endsWith("/SKILL.md")) return@mapNotNull null
                val folder = path.substringBeforeLast("/")
                val slug = folder.substringAfterLast("/")
                if (!slug.contains(clean, ignoreCase = true)) return@mapNotNull null
                RemoteSkillListing(
                    id = "github:anthropics/skills:$path",
                    name = slug.split('-', '_').joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } },
                    description = "Official Anthropic example skill. Review its instructions before enabling.",
                    source = "anthropics/skills",
                    installs = 0,
                    pageUrl = "https://github.com/anthropics/skills/tree/main/$folder"
                )
            }.take(20)
        }
    }

    suspend fun fetchSkillMarkdown(skillId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (skillId.startsWith("github:anthropics/skills:")) {
                val path = skillId.removePrefix("github:anthropics/skills:")
                require(path.startsWith("skills/") && path.endsWith("/SKILL.md") && !path.contains("..")) {
                    "Invalid Anthropic skill path."
                }
                val markdown = client.newCall(
                    Request.Builder()
                        .url("https://raw.githubusercontent.com/anthropics/skills/main/$path")
                        .header("Accept", "text/markdown, text/plain")
                        .get()
                        .build()
                ).execute().use { response ->
                    if (!response.isSuccessful) error("GitHub returned HTTP ${response.code}.")
                    response.body?.string().orEmpty()
                }
                require(markdown.isNotBlank() && markdown.length <= 512 * 1024) {
                    "The Anthropic skill file was empty or too large."
                }
                return@runCatching markdown
            }
            val segments = skillId.split('/')
            require(segments.size >= 3 && segments.all { it.isNotBlank() }) { "Invalid skills.sh skill ID." }
            val url = "https://skills.sh/api/v1/skills/" + segments.joinToString("/") { encode(it) }
            val root = getJson(url)
            val files = root["files"]?.jsonArray ?: error("This skill has no downloadable file snapshot.")
            val markdown = files.firstNotNullOfOrNull { element ->
                val obj = element as? JsonObject ?: return@firstNotNullOfOrNull null
                val filePath = obj.string("path") ?: return@firstNotNullOfOrNull null
                if (filePath.substringAfterLast('/').equals("SKILL.md", ignoreCase = true)) {
                    obj.string("contents")
                } else null
            }
            require(!markdown.isNullOrBlank()) { "The provider did not return a SKILL.md file." }
            require(markdown.length <= 512 * 1024) { "Skill file exceeds 512 KB." }
            markdown
        }
    }

    private fun getJson(url: String): JsonObject {
        val request = Request.Builder().url(url).header("Accept", "application/json").get().build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Provider returned HTTP ${response.code}.")
            val body = response.body?.string().orEmpty()
            require(body.isNotBlank() && body.length <= 2 * 1024 * 1024) { "Provider returned an empty or oversized response." }
            json.parseToJsonElement(body).jsonObject
        }
    }

    private fun JsonObject.string(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.int(key: String): Int? =
        this[key]?.jsonPrimitive?.contentOrNull?.toIntOrNull()

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
