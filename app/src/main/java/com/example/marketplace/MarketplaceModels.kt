package com.example.marketplace

import kotlinx.serialization.Serializable

enum class MarketplaceTab(val routeValue: String, val label: String) {
    DISCOVER("discover", "Discover"),
    MCP("mcp", "MCP"),
    SKILLS("skills", "Skills"),
    INSTALLED("installed", "Installed")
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
enum class McpConnectionStatus(val label: String) {
    DISCONNECTED("Not connected"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    ERROR("Failed")
}

@Serializable
data class McpToolInfo(
    val name: String,
    val description: String = "",
    val inputSchemaJson: String = "{\"type\":\"object\",\"properties\":{}}"
)

@Serializable
data class McpOAuthSecretState(
    val refreshToken: String? = null,
    val expiresAtEpochMs: Long? = null,
    val tokenEndpoint: String = "",
    val clientId: String = "",
    val clientSecret: String? = null,
    val resourceUrl: String = "",
    val scope: String? = null,
    val tokenEndpointAuthMethods: List<String> = emptyList()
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
    val repoUrl: String = "",
    val iconUrl: String = "",
    val publisher: String = "",
    val version: String = "",
    val license: String = "",
    val isBuiltInCatalog: Boolean = true,
    val sourceProvider: String = if (isBuiltInCatalog) "Air Code" else "Custom",
    val trustedByUser: Boolean = isBuiltInCatalog,
    val installed: Boolean = false,
    val enabled: Boolean = false,
    val discoveredTools: List<McpToolInfo> = emptyList(),
    val lastStatus: McpConnectionStatus = McpConnectionStatus.DISCONNECTED,
    val lastError: String? = null,
    val lastLatencyMs: Long? = null,
    val lastSyncedAt: Long? = null,
    val needsReauth: Boolean = false,
    val oauthClientId: String? = null,
    val oauthScope: String? = null,
    val oauthAuthServerMetadataUrl: String? = null,
    val hasOAuthTokens: Boolean = false,
    val hasResources: Boolean = false,
    val legacySseWarning: String? = null,
    @kotlinx.serialization.Transient
    val oauthSecret: McpOAuthSecretState? = null
) {
    fun hasRequiredAuth(): Boolean {
        if (!requiresAuth) return true
        return hasOAuthTokens || headers.values.any { it.isNotBlank() } || env.values.any { it.isNotBlank() }
    }

    fun hasAnyConfiguredSecrets(): Boolean =
        headers.values.any { it.isNotBlank() } || env.values.any { it.isNotBlank() } || !oauthSecret?.clientSecret.isNullOrBlank()

    fun redactedForPersistence(): McpServerConfig =
        copy(headers = emptyMap(), env = emptyMap(), oauthSecret = null)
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
    val sourceProvider: String = "Air Code",
    val iconUrl: String = "",
    val installs: Int = 0,
    val license: String = "",
    val version: String = "",
    val remoteSkillId: String? = null,
    val trustedByUser: Boolean = true,
    val markdownContent: String,
    val installed: Boolean = false,
    val enabled: Boolean = false,
    val isBuiltInCatalog: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

enum class SkillDiffLineType {
    CONTEXT,
    ADDED,
    REMOVED
}

data class SkillDiffLine(
    val type: SkillDiffLineType,
    val text: String
)

data class SkillUpdatePreview(
    val skillId: String,
    val skillName: String,
    val skillSlug: String,
    val oldVersion: String,
    val newVersion: String,
    val oldSummary: String,
    val newSummary: String,
    val oldMarkdown: String,
    val newMarkdown: String,
    val newLicense: String,
    val diffLines: List<SkillDiffLine>,
    val hasChanges: Boolean
)

@Serializable
data class PendingPiOAuthSession(
    val targetKey: String,
    val serverId: String? = null,
    val serverName: String,
    val serverUrl: String,
    val clientId: String? = null,
    val clientSecret: String? = null,
    val scope: String? = null,
    val authServerMetadataUrl: String? = null,
    val clientRegistration: String? = null,
    val expectedState: String,
    val expectedScope: String? = null,
    val expectedRedirectUrl: String,
    val listing: RemoteMcpListing? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Serializable
data class MarketplacePersistedState(
    val mcpServers: List<McpServerConfig> = emptyList(),
    val skills: List<SkillItemConfig> = emptyList()
)
