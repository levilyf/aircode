package com.example.marketplace

import kotlinx.serialization.Serializable

enum class MarketplaceTab(val routeValue: String, val label: String) {
    MCP("mcp", "MCP Servers"),
    SKILLS("skills", "Skills")
}

enum class MarketplaceCategory(val label: String) {
    ALL("All"),
    INSTALLED("Installed"),
    DOCS("Docs & Knowledge"),
    CODE_GIT("Git & Code"),
    WEB_DATA("Data & APIs"),
    WORKFLOW("Workflow"),
    SECURITY("Security")
}

@Serializable
enum class McpTransport(val label: String) {
    STREAMABLE_HTTP("Streamable HTTP"),
    SSE("SSE"),
    STDIO("Local Stdio")
}

@Serializable
enum class McpConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

@Serializable
data class McpToolInfo(
    val name: String,
    val description: String = "",
    val inputSchemaJson: String = "{\"type\":\"object\",\"properties\":{}}"
)

@Serializable
data class McpServerConfig(
    val id: String,
    val slug: String,
    val name: String,
    val summary: String,
    val category: MarketplaceCategory = MarketplaceCategory.WEB_DATA,
    val transport: McpTransport = McpTransport.STREAMABLE_HTTP,
    val url: String = "",
    val command: String = "",
    val args: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val env: Map<String, String> = emptyMap(),
    val requiresAuth: Boolean = false,
    val authHeaderName: String = "Authorization",
    val authHint: String = "Bearer token or API key",
    val docsUrl: String = "",
    val installed: Boolean = false,
    val enabled: Boolean = false,
    val isBuiltInCatalog: Boolean = true,
    val discoveredTools: List<McpToolInfo> = emptyList(),
    val lastStatus: McpConnectionStatus = McpConnectionStatus.DISCONNECTED,
    val lastError: String? = null,
    val lastLatencyMs: Long? = null,
    val lastSyncedAt: Long? = null
) {
    fun hasRequiredAuth(): Boolean {
        if (!requiresAuth) return true
        return headers.values.any { it.isNotBlank() } || env.values.any { it.isNotBlank() }
    }
}

@Serializable
data class SkillItemConfig(
    val id: String,
    val slug: String,
    val name: String,
    val summary: String,
    val category: MarketplaceCategory = MarketplaceCategory.CODE_GIT,
    val author: String = "Air Code",
    val tags: List<String> = emptyList(),
    val sourceUrl: String? = null,
    val markdownContent: String,
    val installed: Boolean = false,
    val enabled: Boolean = false,
    val isBuiltInCatalog: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class MarketplacePersistedState(
    val mcpServers: List<McpServerConfig> = emptyList(),
    val skills: List<SkillItemConfig> = emptyList()
)
