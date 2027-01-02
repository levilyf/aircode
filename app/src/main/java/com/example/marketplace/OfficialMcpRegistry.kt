package com.example.marketplace

import com.example.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

enum class OAuthStrategy(val wireValue: String) {
    AUTO_DETECT("AUTO_DETECT"),
    DCR("DCR"),
    CIMD("CIMD"),
    PRE_REGISTERED("PRE_REGISTERED"),
    REGISTRATION_REQUIRED("REGISTRATION_REQUIRED")
}

data class OfficialMcpProvider(
    val providerId: String,
    val displayName: String,
    val description: String,
    val category: String,
    val iconKey: String,
    val officialEndpoint: String,
    val verifiedDomain: String,
    val verifiedPathPrefix: String,
    val officialDocsUrl: String,
    val verificationSource: String,
    val verified: Boolean = true,
    val authStrategy: OAuthStrategy,
    val registrationRequirement: String,
    val supportedScopes: List<String> = emptyList(),
    val requiresClientId: Boolean = false,
    val requiresClientSecret: Boolean = false,
    val redirectUri: String = MCP_OAUTH_REDIRECT_URI,
    val issuer: String? = null,
    val authorizationEndpoint: String? = null,
    val tokenEndpoint: String? = null,
    val revocationEndpoint: String? = null,
    val supportsDcr: Boolean = false,
    val supportsCimd: Boolean = false,
    val supportsPkce: Boolean = true,
    val clientIdConfigKey: String? = null,
    val setupNotes: String = ""
)

data class OfficialEndpointVerification(
    val verified: Boolean,
    val reason: String,
    val provider: OfficialMcpProvider? = null
)

/**
 * Separate trust & verification allowlist for Air Code's Official MCP Marketplace.
 *
 * Mirrors `runtime-src/official-mcp-providers.json`. An integration is shown in the
 * Official tab ONLY when its HTTPS endpoint exactly matches a verified provider host
 * and path prefix — never by display name, slug, or logo alone.
 *
 * Public OAuth Client IDs and optional CIMD / token-exchange broker URLs are read from
 * `BuildConfig` (configured via Secrets / `.env`). Private `client_secret` values are
 * never bundled in the Android APK.
 */
object OfficialMcpRegistry {

    val providers: List<OfficialMcpProvider> = listOf(
        OfficialMcpProvider(
            providerId = "github",
            displayName = "GitHub",
            description = "Access repositories, issues, pull requests, actions, and code search via GitHub's official remote MCP server.",
            category = "Developer Tools",
            iconKey = "github",
            officialEndpoint = "https://api.githubcopilot.com/mcp/",
            verifiedDomain = "api.githubcopilot.com",
            verifiedPathPrefix = "/mcp",
            officialDocsUrl = "https://github.com/github/github-mcp-server",
            verificationSource = "https://github.com/github/github-mcp-server",
            verified = true,
            authStrategy = OAuthStrategy.PRE_REGISTERED,
            registrationRequirement = "AIRCODE_OAUTH_APP",
            supportedScopes = listOf("repo", "read:org", "read:user"),
            requiresClientId = true,
            requiresClientSecret = true,
            redirectUri = MCP_OAUTH_REDIRECT_URI,
            issuer = "https://github.com/login/oauth",
            authorizationEndpoint = "https://github.com/login/oauth/authorize",
            tokenEndpoint = "https://github.com/login/oauth/access_token",
            supportsDcr = false,
            supportsCimd = false,
            supportsPkce = true,
            clientIdConfigKey = "AIRCODE_GITHUB_OAUTH_CLIENT_ID",
            setupNotes = "GitHub does not support DCR or CIMD for remote MCP. Register Air Code's own GitHub OAuth App once with callback URI aircode://oauth/callback, set AIRCODE_GITHUB_OAUTH_CLIENT_ID in Secrets, and configure AIRCODE_OAUTH_BROKER_URL if GitHub requires a confidential client_secret."
        ),
        OfficialMcpProvider(
            providerId = "notion",
            displayName = "Notion",
            description = "Search workspaces, read and update pages, and query databases using Notion's official hosted MCP server.",
            category = "Productivity",
            iconKey = "notion",
            officialEndpoint = "https://mcp.notion.com/mcp",
            verifiedDomain = "mcp.notion.com",
            verifiedPathPrefix = "/mcp",
            officialDocsUrl = "https://developers.notion.com/docs/mcp",
            verificationSource = "https://developers.notion.com/docs/mcp",
            verified = true,
            authStrategy = OAuthStrategy.AUTO_DETECT,
            registrationRequirement = "NONE_DCR",
            supportedScopes = emptyList(),
            requiresClientId = false,
            requiresClientSecret = false,
            redirectUri = MCP_OAUTH_REDIRECT_URI,
            supportsDcr = true,
            supportsCimd = false,
            supportsPkce = true,
            clientIdConfigKey = null,
            setupNotes = "Notion supports OAuth 2.1 with PKCE and RFC 7591 Dynamic Client Registration. Connect launches browser sign-in automatically."
        ),
        OfficialMcpProvider(
            providerId = "linear",
            displayName = "Linear",
            description = "Inspect issues, projects, cycles, and team workflows through Linear's official remote MCP server.",
            category = "Project Management",
            iconKey = "linear",
            officialEndpoint = "https://mcp.linear.app/mcp",
            verifiedDomain = "mcp.linear.app",
            verifiedPathPrefix = "/mcp",
            officialDocsUrl = "https://linear.app/docs/mcp",
            verificationSource = "https://linear.app/docs/mcp",
            verified = true,
            authStrategy = OAuthStrategy.AUTO_DETECT,
            registrationRequirement = "NONE_DCR",
            supportedScopes = emptyList(),
            requiresClientId = false,
            requiresClientSecret = false,
            redirectUri = MCP_OAUTH_REDIRECT_URI,
            supportsDcr = true,
            supportsCimd = false,
            supportsPkce = true,
            clientIdConfigKey = null,
            setupNotes = "Linear supports OAuth 2.1 with PKCE and RFC 7591 Dynamic Client Registration. Connect launches browser sign-in automatically."
        ),
        OfficialMcpProvider(
            providerId = "sentry",
            displayName = "Sentry",
            description = "Query issues, stack traces, releases, and error trends using Sentry's official hosted MCP server.",
            category = "Observability",
            iconKey = "sentry",
            officialEndpoint = "https://mcp.sentry.dev/mcp",
            verifiedDomain = "mcp.sentry.dev",
            verifiedPathPrefix = "/mcp",
            officialDocsUrl = "https://mcp.sentry.dev/",
            verificationSource = "https://mcp.sentry.dev/",
            verified = true,
            authStrategy = OAuthStrategy.AUTO_DETECT,
            registrationRequirement = "NONE_DCR",
            supportedScopes = emptyList(),
            requiresClientId = false,
            requiresClientSecret = false,
            redirectUri = MCP_OAUTH_REDIRECT_URI,
            supportsDcr = true,
            supportsCimd = false,
            supportsPkce = true,
            clientIdConfigKey = null,
            setupNotes = "Sentry supports OAuth 2.1 with PKCE and RFC 7591 Dynamic Client Registration. Connect launches browser sign-in automatically."
        ),
        OfficialMcpProvider(
            providerId = "slack",
            displayName = "Slack",
            description = "Read channels, search messages, and interact with Slack workspaces through Slack's official MCP server.",
            category = "Communication",
            iconKey = "slack",
            officialEndpoint = "https://mcp.slack.com/mcp",
            verifiedDomain = "mcp.slack.com",
            verifiedPathPrefix = "/mcp",
            officialDocsUrl = "https://docs.slack.dev/ai/mcp-server/",
            verificationSource = "https://docs.slack.dev/ai/mcp-server/",
            verified = true,
            authStrategy = OAuthStrategy.PRE_REGISTERED,
            registrationRequirement = "AIRCODE_OAUTH_APP",
            supportedScopes = listOf("mcp:connect"),
            requiresClientId = true,
            requiresClientSecret = true,
            redirectUri = MCP_OAUTH_REDIRECT_URI,
            issuer = "https://slack.com",
            authorizationEndpoint = "https://slack.com/oauth/v2/authorize",
            tokenEndpoint = "https://slack.com/api/oauth.v2.access",
            revocationEndpoint = "https://slack.com/api/auth.revoke",
            supportsDcr = false,
            supportsCimd = false,
            supportsPkce = true,
            clientIdConfigKey = "AIRCODE_SLACK_OAUTH_CLIENT_ID",
            setupNotes = "Slack requires a pre-registered Slack App with the mcp:connect scope and workspace admin approval. Set AIRCODE_SLACK_OAUTH_CLIENT_ID in Secrets and configure AIRCODE_OAUTH_BROKER_URL for confidential token exchange."
        ),
        OfficialMcpProvider(
            providerId = "google-drive",
            displayName = "Google Drive",
            description = "Search, inspect, and reference Drive files and Docs via Google's official Drive MCP endpoint.",
            category = "Storage & Docs",
            iconKey = "google_drive",
            officialEndpoint = "https://drivemcp.googleapis.com/mcp/v1",
            verifiedDomain = "drivemcp.googleapis.com",
            verifiedPathPrefix = "/mcp",
            officialDocsUrl = "https://developers.google.com/workspace/drive/api/guides/about-sdk",
            verificationSource = "https://developers.google.com/workspace/drive/api/guides/about-sdk",
            verified = true,
            authStrategy = OAuthStrategy.PRE_REGISTERED,
            registrationRequirement = "AIRCODE_OAUTH_APP",
            supportedScopes = listOf("https://www.googleapis.com/auth/drive.readonly"),
            requiresClientId = true,
            requiresClientSecret = false,
            redirectUri = MCP_OAUTH_REDIRECT_URI,
            issuer = "https://accounts.google.com",
            authorizationEndpoint = "https://accounts.google.com/o/oauth2/v2/auth",
            tokenEndpoint = "https://oauth2.googleapis.com/token",
            revocationEndpoint = "https://oauth2.googleapis.com/revoke",
            supportsDcr = false,
            supportsCimd = false,
            supportsPkce = true,
            clientIdConfigKey = "AIRCODE_GOOGLE_OAUTH_CLIENT_ID",
            setupNotes = "Google Drive MCP requires a pre-registered Google Cloud OAuth 2.0 client ID with Drive API enabled. Set AIRCODE_GOOGLE_OAUTH_CLIENT_ID in Secrets."
        )
    )

    fun findById(providerId: String?): OfficialMcpProvider? {
        val clean = providerId?.trim()?.lowercase(Locale.US).orEmpty()
        if (clean.isEmpty()) return null
        return providers.firstOrNull { it.providerId.equals(clean, ignoreCase = true) }
    }

    /**
     * Strictly verifies an MCP endpoint URL against the official allowlist.
     * Never trusts display name, title, slug, publisher claim, or non-HTTPS URLs.
     */
    fun verifyOfficialEndpoint(rawUrl: String?): OfficialEndpointVerification {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            return OfficialEndpointVerification(false, "missing_url")
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return OfficialEndpointVerification(false, "invalid_url")
        if (!parsed.isHttps) {
            return OfficialEndpointVerification(false, "insecure_scheme")
        }
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            return OfficialEndpointVerification(false, "embedded_credentials")
        }
        val host = parsed.host.lowercase(Locale.US)
        val pathWithSlash = parsed.encodedPath.let { if (it.endsWith("/")) it else "$it/" }

        for (provider in providers) {
            if (!provider.verified) continue
            val expectedHost = provider.verifiedDomain.lowercase(Locale.US)
            val normalizedPrefix = provider.verifiedPathPrefix.trim().trimEnd('/').ifEmpty { "/" }
            val prefixWithSlash = if (normalizedPrefix == "/") "/" else "$normalizedPrefix/"
            if (host == expectedHost && (pathWithSlash == prefixWithSlash || pathWithSlash.startsWith(prefixWithSlash))) {
                return OfficialEndpointVerification(true, "allowlist_match", provider)
            }
        }
        return OfficialEndpointVerification(false, "unlisted_endpoint")
    }

    fun isVerifiedOfficial(listing: RemoteMcpListing): Boolean =
        verifyOfficialEndpoint(listing.endpoint).verified

    fun configuredClientId(provider: OfficialMcpProvider): String? = when (provider.clientIdConfigKey) {
        "AIRCODE_GITHUB_OAUTH_CLIENT_ID" -> BuildConfig.AIRCODE_GITHUB_OAUTH_CLIENT_ID.trim().ifBlank { null }
        "AIRCODE_SLACK_OAUTH_CLIENT_ID" -> BuildConfig.AIRCODE_SLACK_OAUTH_CLIENT_ID.trim().ifBlank { null }
        "AIRCODE_GOOGLE_OAUTH_CLIENT_ID" -> BuildConfig.AIRCODE_GOOGLE_OAUTH_CLIENT_ID.trim().ifBlank { null }
        else -> null
    }

    fun configuredCimdBaseUrl(): String? =
        BuildConfig.AIRCODE_CIMD_BASE_URL.trim().trimEnd('/').ifBlank { null }
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }

    fun configuredTokenBrokerUrl(): String? =
        BuildConfig.AIRCODE_OAUTH_BROKER_URL.trim().ifBlank { null }
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }

    fun isConnectReady(provider: OfficialMcpProvider): Boolean {
        if (!provider.verified) return false
        return when (provider.authStrategy) {
            OAuthStrategy.AUTO_DETECT, OAuthStrategy.DCR -> true
            OAuthStrategy.CIMD -> configuredCimdBaseUrl() != null
            OAuthStrategy.PRE_REGISTERED -> {
                val hasClientId = configuredClientId(provider) != null
                val hasBrokerIfNeeded = !provider.requiresClientSecret || configuredTokenBrokerUrl() != null
                hasClientId && hasBrokerIfNeeded
            }
            OAuthStrategy.REGISTRATION_REQUIRED -> false
        }
    }

    fun authMethodBadgeLabel(provider: OfficialMcpProvider): String = when {
        provider.supportsDcr -> "OAuth · Auto DCR"
        provider.supportsCimd && configuredCimdBaseUrl() != null -> "OAuth · CIMD"
        provider.authStrategy == OAuthStrategy.PRE_REGISTERED && isConnectReady(provider) -> "OAuth · Ready"
        provider.authStrategy == OAuthStrategy.PRE_REGISTERED && configuredClientId(provider) == null -> "OAuth · App Registration Required"
        provider.authStrategy == OAuthStrategy.PRE_REGISTERED && provider.requiresClientSecret && configuredTokenBrokerUrl() == null -> "OAuth · Broker Required"
        else -> "OAuth"
    }

    fun toRemoteMcpListing(provider: OfficialMcpProvider): RemoteMcpListing = RemoteMcpListing(
        id = "official:${provider.providerId}",
        name = provider.displayName,
        description = provider.description,
        endpoint = provider.officialEndpoint,
        transport = McpTransport.STREAMABLE_HTTP,
        sourceUrl = provider.officialDocsUrl,
        sourceProvider = "Air Code Verified Official",
        publisher = provider.displayName,
        docsUrl = provider.officialDocsUrl,
        repoUrl = provider.verificationSource.takeIf { it.contains("github.com/") }.orEmpty(),
        requiresAuth = true,
        authHeaderName = "Authorization",
        authHint = authMethodBadgeLabel(provider),
        isFirstPartyOfficial = true
    )

    fun rejectUnverifiedForOfficialCatalog(listing: RemoteMcpListing): Result<OfficialMcpProvider> {
        val result = verifyOfficialEndpoint(listing.endpoint)
        val provider = result.provider
        return if (result.verified && provider != null) {
            Result.success(provider)
        } else {
            Result.failure(
                SecurityException("Unverified endpoint rejected from Official MCP catalog (${result.reason}).")
            )
        }
    }
}
