package com.example.marketplace

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.ln
import kotlin.math.min

data class RemoteMcpListing(
    val id: String,
    val name: String,
    val description: String,
    val endpoint: String,
    val transport: McpTransport,
    val sourceUrl: String,
    val sourceProvider: String = "Official MCP Registry",
    val publisher: String = "",
    val version: String = "",
    val docsUrl: String = "",
    val repoUrl: String = "",
    val iconUrl: String = "",
    val requiresAuth: Boolean = false,
    val authHeaderName: String = "Authorization",
    val authHint: String = "Bearer token or API key",
    val isFirstPartyOfficial: Boolean = false
)

data class RemoteMcpFeedOutcome(
    val listings: List<RemoteMcpListing>,
    val nextCursor: String? = null
)

data class RemoteSkillListing(
    val id: String,
    val name: String,
    val description: String,
    val source: String,
    val sourceProvider: String = "skills.sh",
    val installs: Int = 0,
    val pageUrl: String,
    val iconUrl: String = "",
    val license: String = "",
    val version: String = ""
)

data class RemoteSkillPreview(
    val listing: RemoteSkillListing,
    val document: ImportedSkillDocument,
    val rawUrl: String,
    val fetchedLicense: String = listing.license
)

data class RemoteSkillsSearchOutcome(
    val listings: List<RemoteSkillListing>,
    val unavailableProviders: List<String> = emptyList()
)

/**
 * Read-only discovery adapters for the Official MCP Registry, skills.sh, and anthropics/skills on GitHub.
 * Enforces HTTPS, redirect checks, and response byte bounds.
 */
class MarketplaceDiscoveryClient(
    private val client: OkHttpClient = defaultDiscoveryClient(),
    private val protocolClient: McpProtocolClient = McpProtocolClient(client),
    private val mcpRegistryBaseUrl: String = "https://registry.modelcontextprotocol.io",
    private val skillsShBaseUrl: String = "https://skills.sh",
    private val githubApiBaseUrl: String = "https://api.github.com",
    private val githubRawBaseUrl: String = "https://raw.githubusercontent.com",
    private val requireHttpsEndpoints: Boolean = true
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun browseMcpFeed(
        cursor: String? = null,
        limit: Int = 30,
        officialOnly: Boolean = false
    ): Result<RemoteMcpFeedOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            if (officialOnly && cursor.isNullOrBlank()) {
                val results = coroutineScope {
                    OFFICIAL_MCP_NAMESPACES.map { prefix ->
                        async {
                            runCatching {
                                val url = "${mcpRegistryBaseUrl.trimEnd('/')}/v0.1/servers?search=${encode(prefix)}&version=latest&limit=15"
                                parseMcpRegistryResponse(getJson(url))
                            }.getOrNull()
                        }
                    }.awaitAll()
                }
                if (results.all { it == null }) {
                    throw IllegalStateException("Could not reach the Official MCP Registry.")
                }
                val official = results
                    .filterNotNull()
                    .flatten()
                    .filter { it.isFirstPartyOfficial }
                    .distinctBy { it.id }
                    .sortedBy { it.name.lowercase(Locale.US) }
                return@runCatching RemoteMcpFeedOutcome(listings = official, nextCursor = null)
            }
            val safeLimit = limit.coerceIn(1, 100)
            val cursorParam = if (!cursor.isNullOrBlank()) "&cursor=${encode(cursor)}" else ""
            val url = "${mcpRegistryBaseUrl.trimEnd('/')}/v0.1/servers?version=latest&limit=$safeLimit$cursorParam"
            val root = getJson(url)
            val rawListings = parseMcpRegistryResponse(root)
            val filtered = if (officialOnly) rawListings.filter { it.isFirstPartyOfficial } else rawListings
            val nextCursor = (root["metadata"] as? JsonObject)?.string("nextCursor")
            RemoteMcpFeedOutcome(listings = filtered, nextCursor = nextCursor)
        }
    }

    suspend fun searchMcp(query: String): Result<List<RemoteMcpListing>> =
        searchMcpFeed(query = query, cursor = null, officialOnly = false).map { it.listings }

    suspend fun searchMcpFeed(
        query: String,
        cursor: String? = null,
        officialOnly: Boolean = false
    ): Result<RemoteMcpFeedOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            require(clean.length >= 3) { "Enter at least 3 characters to search the MCP Registry." }
            val collected = LinkedHashMap<String, RemoteMcpListing>()
            var nextCursor: String? = null

            if (cursor.isNullOrBlank()) {
                val tokens = tokenizeSearchQuery(clean)
                val primaryVendor = tokens.firstOrNull { it.length >= 2 } ?: clean.lowercase(Locale.US)
                val namespacePrefixes = buildList {
                    add("io.github.$primaryVendor/")
                    add("com.$primaryVendor")
                    add("app.$primaryVendor")
                    add("io.$primaryVendor")
                    add("ai.$primaryVendor")
                    add("co.$primaryVendor")
                }.distinct()

                // Fire targeted reverse-DNS namespace probes in parallel so official MCPs like
                // io.github.github/github-mcp-server aren't buried past page 10 of 1,000+ community entries.
                val probeResults = coroutineScope {
                    val nsJobs = namespacePrefixes.map { prefix ->
                        async {
                            runCatching {
                                val url = "${mcpRegistryBaseUrl.trimEnd('/')}/v0.1/servers?search=${encode(prefix)}&version=latest&limit=15"
                                parseMcpRegistryResponse(getJson(url))
                            }.getOrNull()
                        }
                    }
                    val broadJob = if (!officialOnly) {
                        async {
                            runCatching {
                                val url = "${mcpRegistryBaseUrl.trimEnd('/')}/v0.1/servers?search=${encode(clean)}&version=latest&limit=100"
                                val root = getJson(url)
                                parseMcpRegistryResponse(root) to (root["metadata"] as? JsonObject)?.string("nextCursor")
                            }.getOrNull()
                        }
                    } else null
                    nsJobs.awaitAll() to broadJob?.await()
                }

                val nsLists = probeResults.first
                val broadPair = probeResults.second
                val anyProbeOk = nsLists.any { it != null } || broadPair != null
                if (!anyProbeOk) {
                    throw IllegalStateException("MCP Registry search failed.")
                }

                nsLists.filterNotNull().flatten().forEach { collected.putIfAbsent(it.id, it) }
                if (broadPair != null) {
                    broadPair.first.forEach { collected.putIfAbsent(it.id, it) }
                    nextCursor = broadPair.second
                }

                // In officialOnly mode, also pull a broad query when namespace probes find nothing
                // (e.g. searching a product name like "context7" hosted under "io.github.upstash/context7").
                if (officialOnly && collected.values.none { it.isFirstPartyOfficial && matchesVendorOrQuery(it, clean, tokens) }) {
                    val broadFallback = runCatching {
                        val url = "${mcpRegistryBaseUrl.trimEnd('/')}/v0.1/servers?search=${encode(clean)}&version=latest&limit=100"
                        getJson(url)
                    }.getOrNull()
                    if (broadFallback != null) {
                        parseMcpRegistryResponse(broadFallback).forEach { collected.putIfAbsent(it.id, it) }
                        nextCursor = null
                    }
                }

                if (!officialOnly && collected.size < 8 && !nextCursor.isNullOrBlank()) {
                    val secondUrl = "${mcpRegistryBaseUrl.trimEnd('/')}/v0.1/servers?search=${encode(clean)}&version=latest&limit=100&cursor=${encode(nextCursor)}"
                    runCatching { getJson(secondUrl) }.getOrNull()?.let { secondRoot ->
                        parseMcpRegistryResponse(secondRoot).forEach { collected.putIfAbsent(it.id, it) }
                        nextCursor = (secondRoot["metadata"] as? JsonObject)?.string("nextCursor")
                    }
                }
            } else {
                val url = "${mcpRegistryBaseUrl.trimEnd('/')}/v0.1/servers?search=${encode(clean)}&version=latest&limit=100&cursor=${encode(cursor)}"
                val root = getJson(url)
                nextCursor = (root["metadata"] as? JsonObject)?.string("nextCursor")
                parseMcpRegistryResponse(root).forEach { collected.putIfAbsent(it.id, it) }
            }

            val candidates = if (officialOnly) {
                val tokens = tokenizeSearchQuery(clean)
                collected.values.filter { it.isFirstPartyOfficial && matchesVendorOrQuery(it, clean, tokens) }
            } else {
                collected.values.toList()
            }
            val ranked = rankMcpListings(candidates, clean)
            RemoteMcpFeedOutcome(listings = ranked, nextCursor = if (officialOnly) null else nextCursor)
        }
    }

    private fun matchesVendorOrQuery(listing: RemoteMcpListing, cleanQuery: String, tokens: List<String>): Boolean {
        val hay = "${listing.id} ${listing.name} ${listing.publisher} ${listing.description}".lowercase(Locale.US)
        val q = cleanQuery.trim().lowercase(Locale.US)
        if (hay.contains(q)) return true
        return tokens.isNotEmpty() && tokens.all { hay.contains(it) }
    }

    internal fun parseMcpRegistryResponse(root: JsonObject): List<RemoteMcpListing> {
        val records = root["servers"]?.jsonArray ?: JsonArray(emptyList())
        return records.mapNotNull { element ->
            val wrapper = element as? JsonObject ?: return@mapNotNull null
            val server = wrapper["server"] as? JsonObject ?: wrapper
            val rawName = server.string("name") ?: return@mapNotNull null
            val title = server.string("title") ?: formatMcpTitleFromName(rawName)
            val description = server.string("description").orEmpty()
            val version = server.string("version").orEmpty()
            val websiteUrl = server.string("websiteUrl").orEmpty()
            val repoUrl = (server["repository"] as? JsonObject)?.string("url").orEmpty()
            val docsUrl = websiteUrl.ifBlank { repoUrl }
            val publisher = rawName.substringBefore('/', missingDelimiterValue = "").ifBlank {
                extractGithubOwner(repoUrl).orEmpty()
            }
            val iconUrl = extractBestRasterIconUrl(server, repoUrl)

            val remotes = server["remotes"] as? JsonArray ?: JsonArray(emptyList())
            val selectedRemote = selectBestRemote(remotes) ?: return@mapNotNull null

            val remoteHeaders = selectedRemote["headers"] as? JsonArray ?: JsonArray(emptyList())
            val authHeaderObj = remoteHeaders.firstNotNullOfOrNull { item ->
                item as? JsonObject
            }
            val headerName = authHeaderObj?.string("name").orEmpty()
            val headerDesc = authHeaderObj?.string("description").orEmpty()
            val isRequiredHeader = authHeaderObj?.bool("isRequired") ?: false
            val isSecretHeader = authHeaderObj?.bool("isSecret") ?: false
            val requiresAuth = remoteHeaders.isNotEmpty() && (isRequiredHeader || isSecretHeader || headerName.isNotBlank())

            val endpoint = selectedRemote.string("url")!!
            val resolvedDesc = description.ifBlank { "MCP server listed in the official registry." }
            val official = isFirstPartyOfficialMcp(
                rawName = rawName,
                title = title,
                description = resolvedDesc,
                repoUrl = repoUrl,
                endpoint = endpoint
            )

            RemoteMcpListing(
                id = rawName,
                name = title,
                description = resolvedDesc,
                endpoint = endpoint,
                transport = selectedRemote.toMcpTransport()!!,
                sourceUrl = docsUrl.ifBlank { "https://registry.modelcontextprotocol.io" },
                sourceProvider = "Official MCP Registry",
                publisher = publisher,
                version = version,
                docsUrl = docsUrl,
                repoUrl = repoUrl,
                iconUrl = iconUrl,
                requiresAuth = requiresAuth,
                authHeaderName = headerName.ifBlank { "Authorization" },
                authHint = headerDesc.ifBlank {
                    if (requiresAuth) "Required header (${headerName.ifBlank { "Authorization" }})" else "Optional API key or token"
                },
                isFirstPartyOfficial = official
            )
        }.distinctBy { it.id }
    }

    internal fun isFirstPartyOfficialMcp(
        rawName: String,
        title: String,
        description: String,
        repoUrl: String,
        endpoint: String
    ): Boolean {
        val idLower = rawName.trim().lowercase(Locale.US)
        val titleLower = title.trim().lowercase(Locale.US)
        val descLower = description.trim().lowercase(Locale.US)

        if (BLOCKED_WRAPPER_PREFIXES.any { idLower.startsWith(it) }) return false
        if (
            titleLower.contains("unofficial") ||
            titleLower.contains("payg") ||
            titleLower.contains("per-query") ||
            titleLower.contains("buy per") ||
            titleLower.contains("$0.") ||
            descLower.startsWith("unofficial") ||
            descLower.contains("buy per-query") ||
            descLower.contains("payg")
        ) {
            return false
        }

        val endpointHost = endpoint.substringAfter("://", "").substringBefore('/').substringBefore(':').lowercase(Locale.US)
        val repoOwner = extractGithubOwner(repoUrl)?.lowercase(Locale.US)
        val tail = idLower.substringAfterLast('/')
        if (tail.endsWith("-fork") || tail.endsWith("-unofficial") || tail.endsWith("-proxy")) return false

        // 1. GitHub-namespace servers: owner in io.github.<owner>/ must match github.com/<owner>/ repo
        //    and cannot be a third-party proxy on workers.dev / apify.
        if (idLower.startsWith("io.github.")) {
            val owner = idLower.removePrefix("io.github.").substringBefore('/').trim()
            if (owner.isBlank()) return false
            if (endpointHost.endsWith(".workers.dev") || endpointHost.contains("apify")) return false
            val matchesRepo = repoOwner != null && repoOwner == owner
            val matchesEndpoint = endpointHost.contains(owner)
            return matchesRepo || matchesEndpoint
        }

        // 2. Reverse-DNS domain-verified namespaces: <tld>.<vendor>[.sub]/...
        val namespace = idLower.substringBefore('/', missingDelimiterValue = "")
        val parts = namespace.split('.').filter { it.isNotBlank() }
        if (parts.size >= 2 && parts[0] in OFFICIAL_TLDS) {
            val vendor = parts[1]
            if (vendor.length < 2) return false
            // Confirm the endpoint host or repository actually belongs to this vendor (blocks spoofed/wrapper domains).
            val hostMatchesVendor = endpointHost == "$vendor.${parts[0]}" ||
                endpointHost.endsWith(".$vendor.${parts[0]}") ||
                endpointHost.split('.').any { it == vendor }
            val repoMatchesVendor = repoOwner != null && repoOwner == vendor
            return hostMatchesVendor || repoMatchesVendor
        }
        return false
    }

    private fun extractBestRasterIconUrl(server: JsonObject, repoUrl: String): String {
        val icons = server["icons"] as? JsonArray
        val rasterFromRegistry = icons?.firstNotNullOfOrNull { elem ->
            val obj = elem as? JsonObject ?: return@firstNotNullOfOrNull null
            val src = obj.string("src") ?: return@firstNotNullOfOrNull null
            val mime = obj.string("mimeType").orEmpty().lowercase()
            if (mime.contains("svg") || src.substringBefore('?').endsWith(".svg", ignoreCase = true)) {
                return@firstNotNullOfOrNull null
            }
            runCatching { MarketplaceSecurity.validateRemoteUrl(src, requireHttps = true) }.getOrNull()
        }
        if (!rasterFromRegistry.isNullOrBlank()) return rasterFromRegistry

        val ghOwner = extractGithubOwner(repoUrl)
        return if (!ghOwner.isNullOrBlank()) "https://github.com/$ghOwner.png?size=128" else ""
    }

    private fun extractGithubOwner(repoUrl: String): String? {
        if (repoUrl.isBlank()) return null
        val match = Regex("""^https?://github\.com/([A-Za-z0-9_.-]+)(?:/|$)""").find(repoUrl.trim())
        return match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun deriveGithubOwnerIconUrl(source: String): String {
        val parts = source.trim().split('/')
        if (parts.size < 2) return ""
        val owner = parts[0]
        if (owner.contains('.') || !owner.matches(Regex("""^[A-Za-z0-9-]+$"""))) return ""
        return "https://github.com/$owner.png?size=128"
    }

    private fun formatMcpTitleFromName(rawName: String): String {
        val tail = rawName.substringAfterLast('/')
        val tailLower = tail.lowercase(Locale.US)
        val genericTails = setOf("mcp", "server", "mcp-server", "remote", "api", "remote-mcp")
        if (tailLower in genericTails) {
            val ns = rawName.substringBefore('/', missingDelimiterValue = "")
            val parts = ns.split('.').filter { it.isNotBlank() }
            val meaningful = parts.firstOrNull {
                val p = it.lowercase(Locale.US)
                p !in setOf("com", "org", "net", "io", "dev", "app", "ai", "co", "github", "smithery", "mcp")
            }
            if (!meaningful.isNullOrBlank()) {
                return "${formatSkillTitle(meaningful)} MCP"
            }
        }
        return formatSkillTitle(tail).ifBlank { rawName }
    }

    internal fun rankMcpListings(items: List<RemoteMcpListing>, query: String): List<RemoteMcpListing> {
        val clean = query.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return items
        val tokens = tokenizeSearchQuery(clean)
        if (tokens.isEmpty()) return items

        val scored = items.map { listing ->
            val rel = mcpRelevanceScore(listing, clean, tokens)
            val bonus = mcpQualitySignalAdjustment(listing)
            Triple(listing, rel, rel + bonus)
        }
        val filtered = if (scored.any { it.second > 0 }) scored.filter { it.second > 0 } else scored
        return filtered
            .sortedWith(
                compareByDescending<Triple<RemoteMcpListing, Int, Int>> { it.third }
                    .thenByDescending { it.second }
                    .thenBy { it.first.name.lowercase(Locale.US) }
            )
            .map { it.first }
    }

    private fun mcpRelevanceScore(listing: RemoteMcpListing, cleanQuery: String, tokens: List<String>): Int {
        val idLower = listing.id.lowercase(Locale.US)
        val titleLower = listing.name.lowercase(Locale.US).trim()
        val strippedTitle = titleLower
            .removeSuffix(" mcp server")
            .removeSuffix(" mcp")
            .removeSuffix(" server")
            .trim()
        val publisherLower = listing.publisher.lowercase(Locale.US)
        val descLower = listing.description.lowercase(Locale.US)

        val nsSegments = publisherLower.split('.').filter { it.isNotBlank() }
        val titleWords = wordSet(titleLower)
        val idWords = wordSet(idLower)
        val descWords = wordSet(descLower)

        var score = if (listing.isFirstPartyOfficial) 220 else 0

        // Strong exact vendor/first-party namespace match (e.g. com.notion/mcp, com.stripe/mcp, com.figma.mcp/mcp)
        if (nsSegments.any { it == cleanQuery } || tokens.size == 1 && nsSegments.contains(tokens[0])) {
            score += 120
            // Extra lift for concise official-style paths like com.notion/mcp or com.stripe/mcp
            val tail = idLower.substringAfterLast('/')
            if (tail == "mcp" || tail == cleanQuery || tail == "$cleanQuery-mcp") {
                score += 45
            }
        }
        if (strippedTitle == cleanQuery || titleLower == cleanQuery) {
            score += 100
        } else if (titleLower.startsWith(cleanQuery)) {
            score += 55
        }

        // All query tokens present in title or id
        if (tokens.size >= 2) {
            val allInTitle = tokens.all { it in titleWords || titleLower.contains(it) }
            val allInIdentity = tokens.all { it in idWords || it in titleWords || idLower.contains(it) || titleLower.contains(it) }
            if (allInTitle) score += 60
            else if (allInIdentity) score += 38
        }

        tokens.forEach { tok ->
            when {
                tok in titleWords -> score += 40
                titleLower.contains(tok) -> score += 18
            }
            when {
                tok in idWords -> score += 32
                idLower.contains(tok) -> score += 14
            }
            when {
                tok in descWords -> score += 10
                descLower.contains(tok) -> score += 4
            }
        }
        return score
    }

    private fun mcpQualitySignalAdjustment(listing: RemoteMcpListing): Int {
        var adj = 0
        val titleLower = listing.name.lowercase(Locale.US)
        val descLower = listing.description.lowercase(Locale.US)
        val idLower = listing.id.lowercase(Locale.US)

        if (listing.repoUrl.isNotBlank() || listing.docsUrl.isNotBlank()) adj += 6
        if (listing.iconUrl.isNotBlank()) adj += 4
        if (listing.transport == McpTransport.STREAMABLE_HTTP) adj += 3
        if (idLower.startsWith("ai.smithery/")) adj -= 12

        // Demote keyword-stuffed, pay-per-query, or explicitly unofficial aggregator titles
        if (listing.name.length > 64) adj -= 16
        if (
            titleLower.contains("payg") ||
            titleLower.contains("per-query") ||
            titleLower.contains("$0.") ||
            titleLower.contains("buy per") ||
            titleLower.contains("unofficial") ||
            descLower.startsWith("unofficial")
        ) {
            adj -= 28
        }
        return adj
    }

    private fun selectBestRemote(remotes: JsonArray): JsonObject? {
        val validRemotes = remotes.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val endpoint = obj.string("url") ?: return@mapNotNull null
            val validated = runCatching {
                MarketplaceSecurity.validateRemoteUrl(endpoint, requireHttps = requireHttpsEndpoints)
            }.getOrNull() ?: return@mapNotNull null
            val transport = obj.toMcpTransport() ?: return@mapNotNull null
            Triple(obj, transport, validated)
        }
        return validRemotes.firstOrNull { it.second == McpTransport.STREAMABLE_HTTP }?.first
            ?: validRemotes.firstOrNull { it.second == McpTransport.SSE }?.first
    }

    suspend fun browseSkillsFeed(): Result<RemoteSkillsSearchOutcome> = withContext(Dispatchers.IO) {
        val popularResults = listOf("agent", "code", "design").map { topic -> searchSkills(topic) }
        val anySkillsShOk = popularResults.any { it.isSuccess }
        val skillsShItems = popularResults
            .flatMap { it.getOrDefault(emptyList()) }
            .distinctBy { it.id }
            .sortedByDescending { it.installs }

        val anthropicResult = listAllAnthropicSkills()
        if (!anySkillsShOk && anthropicResult.isFailure) {
            val err = popularResults.firstOrNull { it.isFailure }?.exceptionOrNull()
                ?: anthropicResult.exceptionOrNull()
                ?: IllegalStateException("Skills feed failed to load.")
            return@withContext Result.failure(err)
        }

        val unavailable = buildList {
            if (!anySkillsShOk) add("skills.sh")
            if (anthropicResult.isFailure) add("anthropics/skills")
        }
        val merged = (skillsShItems + anthropicResult.getOrDefault(emptyList()))
            .distinctBy { listing ->
                if (listing.id.startsWith("github:anthropics/skills:")) {
                    listing.source + "/" + listing.id.substringBeforeLast('/').substringAfterLast('/')
                } else {
                    listing.id
                }
            }
            .sortedWith(
                compareByDescending<RemoteSkillListing> { it.installs }
                    .thenBy { it.name.lowercase() }
            )
        Result.success(RemoteSkillsSearchOutcome(listings = merged, unavailableProviders = unavailable))
    }

    suspend fun searchSkillsCombined(query: String): Result<RemoteSkillsSearchOutcome> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) {
            return@withContext Result.failure(IllegalArgumentException("Enter at least 2 characters to search skills."))
        }
        val skillsShPrimary = searchSkills(clean, limit = 50)
        val tokens = tokenizeSearchQuery(clean)

        // Multi-word fallback: if skills.sh returns few results for the full phrase, merge the most specific token.
        val skillsShItems = LinkedHashMap<String, RemoteSkillListing>()
        skillsShPrimary.getOrDefault(emptyList()).forEach { skillsShItems.putIfAbsent(it.id, it) }
        var anySkillsShOk = skillsShPrimary.isSuccess
        if (tokens.size >= 2 && skillsShItems.size < 8) {
            val anchorToken = tokens.maxByOrNull { it.length }?.takeIf { it.length >= 3 }
            if (anchorToken != null && !anchorToken.equals(clean, ignoreCase = true)) {
                val extra = searchSkills(anchorToken, limit = 50)
                if (extra.isSuccess) anySkillsShOk = true
                extra.getOrDefault(emptyList()).forEach { skillsShItems.putIfAbsent(it.id, it) }
            }
        }

        val anthropic = searchAnthropicSkills(clean)

        if (!anySkillsShOk && anthropic.isFailure) {
            val err = skillsShPrimary.exceptionOrNull() ?: anthropic.exceptionOrNull()
                ?: IllegalStateException("Skills search failed.")
            return@withContext Result.failure(err)
        }

        val unavailable = buildList {
            if (!anySkillsShOk) add("skills.sh")
            if (anthropic.isFailure) add("anthropics/skills")
        }
        // Prefer skills.sh entries on duplicates because they carry real install counts.
        val merged = (skillsShItems.values.toList() + anthropic.getOrDefault(emptyList()))
            .distinctBy { listing ->
                if (listing.id.startsWith("github:anthropics/skills:")) {
                    listing.source + "/" + listing.id.substringBeforeLast('/').substringAfterLast('/')
                } else {
                    listing.id
                }
            }
        val ranked = rankSkillListings(merged, clean)
        Result.success(RemoteSkillsSearchOutcome(listings = ranked, unavailableProviders = unavailable))
    }

    internal fun rankSkillListings(items: List<RemoteSkillListing>, query: String): List<RemoteSkillListing> {
        val clean = query.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return items
        val tokens = tokenizeSearchQuery(clean)
        if (tokens.isEmpty()) return items

        val scored = items.map { listing ->
            val rel = skillRelevanceScore(listing, clean, tokens)
            val installTieBreak = if (listing.installs > 0) {
                min(24.0, ln(listing.installs + 1.0) * 1.8).toInt()
            } else {
                0
            }
            Triple(listing, rel, rel + installTieBreak)
        }
        val filtered = if (scored.any { it.second > 0 }) scored.filter { it.second > 0 } else scored
        return filtered
            .sortedWith(
                compareByDescending<Triple<RemoteSkillListing, Int, Int>> { it.third }
                    .thenByDescending { it.second }
                    .thenByDescending { it.first.installs }
                    .thenBy { it.first.name.lowercase(Locale.US) }
            )
            .map { it.first }
    }

    private fun skillRelevanceScore(listing: RemoteSkillListing, cleanQuery: String, tokens: List<String>): Int {
        val nameLower = listing.name.lowercase(Locale.US).trim()
        val slugTail = listing.id.substringAfterLast('/').removeSuffix("/SKILL.md").lowercase(Locale.US)
        val sourceLower = listing.source.lowercase(Locale.US)
        val descLower = listing.description.lowercase(Locale.US)

        val nameWords = wordSet(nameLower) + wordSet(slugTail)
        val sourceWords = wordSet(sourceLower)
        val descWords = wordSet(descLower)

        var score = 0
        if (nameLower == cleanQuery || slugTail == cleanQuery) {
            score += 120
        } else if (nameLower.startsWith(cleanQuery) || slugTail.startsWith(cleanQuery)) {
            score += 50
        }

        if (tokens.size >= 2) {
            val allInName = tokens.all { it in nameWords || nameLower.contains(it) || slugTail.contains(it) }
            val allInIdentity = tokens.all { it in nameWords || it in sourceWords || nameLower.contains(it) || sourceLower.contains(it) }
            if (allInName) score += 65
            else if (allInIdentity) score += 42
        }

        tokens.forEach { tok ->
            when {
                tok in nameWords -> score += 36
                nameLower.contains(tok) || slugTail.contains(tok) -> score += 14
            }
            when {
                tok in sourceWords -> score += 18
                sourceLower.contains(tok) -> score += 7
            }
            when {
                tok in descWords -> score += 8
                descLower.contains(tok) -> score += 3
            }
        }
        return score
    }

    private fun tokenizeSearchQuery(query: String): List<String> =
        query.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
            .distinct()

    private fun wordSet(text: String): Set<String> =
        text.lowercase(Locale.US)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotEmpty() }
            .toSet()

    suspend fun searchSkills(query: String, owner: String? = null, limit: Int = 50): Result<List<RemoteSkillListing>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            require(clean.length >= 2) { "Enter at least 2 characters to search skills." }
            val safeLimit = limit.coerceIn(1, 50)
            val root = getJson("${skillsShBaseUrl.trimEnd('/')}/api/search?q=${encode(clean)}&limit=$safeLimit")
            parseSkillsShResponse(root, ownerFilter = owner)
        }
    }

    internal fun parseSkillsShResponse(root: JsonObject, ownerFilter: String? = null): List<RemoteSkillListing> {
        val records = root["skills"]?.jsonArray ?: root["data"]?.jsonArray ?: JsonArray(emptyList())
        return records.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj.string("id") ?: return@mapNotNull null
            val source = obj.string("source")
                ?: id.split('/').take(2).takeIf { it.size == 2 }?.joinToString("/")
                ?: "Community"
            if (!ownerFilter.isNullOrBlank() && !source.startsWith("${ownerFilter.trim()}/", ignoreCase = true)) {
                return@mapNotNull null
            }
            val rawName = obj.string("name") ?: obj.string("skillId") ?: obj.string("slug") ?: return@mapNotNull null
            RemoteSkillListing(
                id = id,
                name = formatSkillTitle(rawName),
                description = obj.string("description").orEmpty(),
                source = source,
                sourceProvider = "skills.sh",
                installs = obj.int("installs") ?: 0,
                pageUrl = obj.string("url") ?: "${skillsShBaseUrl.trimEnd('/')}/$id",
                iconUrl = deriveGithubOwnerIconUrl(source)
            )
        }.distinctBy { it.id }
    }

    suspend fun listAllAnthropicSkills(): Result<List<RemoteSkillListing>> = withContext(Dispatchers.IO) {
        runCatching {
            val root = getJson("${githubApiBaseUrl.trimEnd('/')}/repos/anthropics/skills/git/trees/main?recursive=1")
            parseAnthropicSkillsTree(root, query = "")
        }
    }

    suspend fun searchAnthropicSkills(query: String): Result<List<RemoteSkillListing>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            require(clean.length >= 2) { "Enter at least 2 characters to search skills." }
            val root = getJson("${githubApiBaseUrl.trimEnd('/')}/repos/anthropics/skills/git/trees/main?recursive=1")
            parseAnthropicSkillsTree(root, clean)
        }
    }

    internal fun parseAnthropicSkillsTree(root: JsonObject, query: String): List<RemoteSkillListing> {
        val paths = root["tree"]?.jsonArray ?: JsonArray(emptyList())
        val tokens = tokenizeSearchQuery(query)
        return paths.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val path = obj.string("path") ?: return@mapNotNull null
            if (!path.startsWith("skills/") || !path.endsWith("/SKILL.md")) return@mapNotNull null
            val folder = path.substringBeforeLast("/")
            val slug = folder.substringAfterLast("/")
            val title = formatSkillTitle(slug)
            if (tokens.isNotEmpty()) {
                val haystack = "$slug $title".lowercase(Locale.US)
                if (tokens.none { haystack.contains(it) }) return@mapNotNull null
            }
            RemoteSkillListing(
                id = "github:anthropics/skills:$path",
                name = title,
                description = "Official Anthropic skill repository entry. Open profile to read SKILL.md.",
                source = "anthropics/skills",
                sourceProvider = "GitHub · anthropics/skills",
                installs = 0,
                pageUrl = "https://github.com/anthropics/skills/tree/main/$folder",
                iconUrl = "https://github.com/anthropics.png?size=128"
            )
        }.take(25)
    }

    suspend fun fetchSkillPreview(listing: RemoteSkillListing): Result<RemoteSkillPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val (rawMarkdown, resolvedSourceUrl, repoLicense) = resolveRemoteSkillMarkdown(listing.id, listing.pageUrl)
            val parsed = protocolClient.parseSkillMarkdown(
                rawMarkdown = rawMarkdown,
                fallbackUrl = resolvedSourceUrl,
                strictExternalValidation = true
            )
            RemoteSkillPreview(
                listing = listing.copy(license = listing.license.ifBlank { repoLicense }),
                document = parsed.copy(license = parsed.license.ifBlank { repoLicense }),
                rawUrl = resolvedSourceUrl,
                fetchedLicense = parsed.license.ifBlank { repoLicense }
            )
        }
    }

    suspend fun fetchSkillMarkdown(skillId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            resolveRemoteSkillMarkdown(skillId, fallbackPageUrl = null).first
        }
    }

    private fun resolveRemoteSkillMarkdown(skillId: String, fallbackPageUrl: String?): Triple<String, String, String> {
        if (skillId.startsWith("github:anthropics/skills:")) {
            val path = skillId.removePrefix("github:anthropics/skills:")
            require(path.startsWith("skills/") && path.endsWith("/SKILL.md") && !path.contains("..")) {
                "Invalid Anthropic skill path."
            }
            val rawUrl = "${githubRawBaseUrl.trimEnd('/')}/anthropics/skills/main/$path"
            val markdown = fetchPlainText(rawUrl, MarketplaceSecurity.MAX_SKILL_MARKDOWN_BYTES)
            return Triple(markdown, rawUrl, "")
        }

        val segments = skillId.split('/')
        require(segments.size >= 3 && segments.all { it.isNotBlank() && it != ".." }) {
            "Invalid remote skill identifier."
        }
        val owner = segments[0]
        val repo = segments[1]
        val skillSlug = segments.drop(2).joinToString("/")

        // 1. Try common GitHub raw paths directly without spending GitHub API tree quota.
        val candidateBranches = listOf("main", "master")
        val candidatePaths = listOf(
            "skills/$skillSlug/SKILL.md",
            ".claude/skills/$skillSlug/SKILL.md",
            "$skillSlug/SKILL.md",
            "SKILL.md"
        ).distinct()

        for (branch in candidateBranches) {
            for (relPath in candidatePaths) {
                if (relPath == "SKILL.md" && !repo.equals(skillSlug, ignoreCase = true)) continue
                val candidateUrl = "${githubRawBaseUrl.trimEnd('/')}/$owner/$repo/$branch/$relPath"
                val attempt = runCatching { fetchPlainText(candidateUrl, MarketplaceSecurity.MAX_SKILL_MARKDOWN_BYTES) }
                if (attempt.isSuccess) {
                    return Triple(attempt.getOrThrow(), candidateUrl, "")
                }
            }
        }

        // 2. Inspect GitHub repo default branch + license and tree if nested (e.g. plugins/.../skills/<slug>/SKILL.md).
        val repoMeta = runCatching { getJson("${githubApiBaseUrl.trimEnd('/')}/repos/$owner/$repo") }.getOrNull()
        val defaultBranch = repoMeta?.string("default_branch") ?: "main"
        val repoLicense = (repoMeta?.get("license") as? JsonObject)?.string("spdx_id")
            ?.takeUnless { it.equals("NOASSERTION", ignoreCase = true) }
            .orEmpty()
        val tree = runCatching {
            getJson("${githubApiBaseUrl.trimEnd('/')}/repos/$owner/$repo/git/trees/${encode(defaultBranch)}?recursive=1")
        }.getOrNull()
        val matchedPath = tree?.get("tree")?.let { it as? JsonArray }?.firstNotNullOfOrNull { entry ->
            val p = (entry as? JsonObject)?.string("path") ?: return@firstNotNullOfOrNull null
            if (p.endsWith("/$skillSlug/SKILL.md", ignoreCase = true) || p.equals("$skillSlug/SKILL.md", ignoreCase = true)) p else null
        }
        if (matchedPath != null) {
            val rawUrl = "${githubRawBaseUrl.trimEnd('/')}/$owner/$repo/$defaultBranch/$matchedPath"
            val markdown = fetchPlainText(rawUrl, MarketplaceSecurity.MAX_SKILL_MARKDOWN_BYTES)
            return Triple(markdown, rawUrl, repoLicense)
        }

        // 3. Fallback: extract archived SKILL.md prose from the public skills.sh skill page.
        val pageUrl = fallbackPageUrl ?: "${skillsShBaseUrl.trimEnd('/')}/$owner/$repo/$skillSlug"
        val extracted = fetchMarkdownFromSkillsShPage(pageUrl, skillSlug)
        return Triple(extracted, pageUrl, repoLicense)
    }

    private fun fetchMarkdownFromSkillsShPage(pageUrl: String, slug: String): String {
        val safeUrl = MarketplaceSecurity.validateRemoteUrl(pageUrl, requireHttps = requireHttpsEndpoints)
        val req = Request.Builder()
            .url(safeUrl)
            .header("Accept", "text/html")
            .get()
            .build()
        val html = MarketplaceSecurity.executeWithSafeRedirects(client, req, requireHttps = requireHttpsEndpoints).use { resp ->
            if (!resp.isSuccessful) error("Skill provider returned HTTP ${resp.code}.")
            MarketplaceSecurity.readLimitedBody(resp, 2 * 1024 * 1024L)
        }
        val descMatch = Regex("""<meta\s+name=["']description["']\s+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(html)
        val description = decodeHtmlEntities(descMatch?.groupValues?.getOrNull(1).orEmpty())
            .ifBlank { "External agent skill from $slug" }
        val proseIdx = html.indexOf("prose prose-invert")
        require(proseIdx >= 0) { "The skill provider does not expose downloadable SKILL.md content for this entry." }
        val startGt = html.indexOf('>', proseIdx)
        require(startGt > proseIdx) { "Could not parse skill instructions from provider page." }
        val slice = html.substring(startGt + 1).substringBefore("</article>").substringBefore("<script")
        val body = htmlToCleanMarkdown(slice)
        require(body.isNotBlank()) { "Skill instructions were empty on provider page." }
        return protocolClient.buildSkillMarkdown(slug = slug, description = description, body = body)
    }

    private fun htmlToCleanMarkdown(htmlFragment: String): String {
        val converted = htmlFragment
            .replace(Regex("""<h1[^>]*>(.*?)</h1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) { "\n# ${stripTags(it.groupValues[1])}\n\n" }
            .replace(Regex("""<h2[^>]*>(.*?)</h2>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) { "\n## ${stripTags(it.groupValues[1])}\n\n" }
            .replace(Regex("""<h3[^>]*>(.*?)</h3>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) { "\n### ${stripTags(it.groupValues[1])}\n\n" }
            .replace(Regex("""<pre[^>]*>(.*?)</pre>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) { "\n```\n${stripTags(it.groupValues[1]).trim()}\n```\n\n" }
            .replace(Regex("""<li[^>]*>(.*?)</li>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) { "- ${stripTags(it.groupValues[1]).trim()}\n" }
            .replace(Regex("""<blockquote[^>]*>(.*?)</blockquote>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) { "\n> ${stripTags(it.groupValues[1]).trim()}\n\n" }
            .replace(Regex("""<p[^>]*>(.*?)</p>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))) { "\n${stripTags(it.groupValues[1]).trim()}\n\n" }
            .let { stripTags(it) }
        return decodeHtmlEntities(converted)
            .lines()
            .joinToString("\n") { it.trimEnd() }
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    private fun stripTags(raw: String): String = raw.replace(Regex("<[^>]+>"), "")

    private fun decodeHtmlEntities(raw: String): String =
        raw.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&apos;", "'")

    private fun fetchPlainText(url: String, maxBytes: Long): String {
        val safeUrl = MarketplaceSecurity.validateRemoteUrl(url, requireHttps = requireHttpsEndpoints)
        val request = Request.Builder()
            .url(safeUrl)
            .header("Accept", "text/markdown, text/plain")
            .get()
            .build()
        return MarketplaceSecurity.executeWithSafeRedirects(client, request, requireHttps = requireHttpsEndpoints).use { resp ->
            if (!resp.isSuccessful) error("Provider returned HTTP ${resp.code}.")
            val ct = resp.header("Content-Type").orEmpty().lowercase()
            if (ct.contains("text/html") || ct.contains("application/xhtml")) {
                error("Provider returned HTML instead of SKILL.md.")
            }
            val body = MarketplaceSecurity.readLimitedBody(resp, maxBytes)
            require(body.isNotBlank()) { "Skill file was empty." }
            body
        }
    }

    private fun getJson(url: String): JsonObject {
        val safeUrl = MarketplaceSecurity.validateRemoteUrl(url, requireHttps = requireHttpsEndpoints)
        val request = Request.Builder()
            .url(safeUrl)
            .header("Accept", "application/json")
            .header("User-Agent", "AirCode-Android")
            .get()
            .build()
        return MarketplaceSecurity.executeWithSafeRedirects(client, request, requireHttps = requireHttpsEndpoints).use { response ->
            if (!response.isSuccessful) {
                error("Provider returned HTTP ${response.code}.")
            }
            val body = MarketplaceSecurity.readLimitedBody(response, 2 * 1024 * 1024L)
            require(body.isNotBlank()) { "Provider returned an empty response." }
            runCatching { json.parseToJsonElement(body).jsonObject }
                .getOrElse { error("Provider returned malformed JSON.") }
        }
    }

    private fun formatSkillTitle(raw: String): String =
        raw.split('-', '_', '/').filter { it.isNotBlank() }
            .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
            .ifBlank { raw }

    private fun JsonObject.toMcpTransport(): McpTransport? = when (string("type").orEmpty().lowercase()) {
        "streamable-http", "streamable_http" -> McpTransport.STREAMABLE_HTTP
        "sse" -> McpTransport.SSE
        else -> null
    }

    private fun JsonObject.string(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.int(key: String): Int? =
        this[key]?.jsonPrimitive?.contentOrNull?.toIntOrNull()

    private fun JsonObject.bool(key: String): Boolean? =
        this[key]?.jsonPrimitive?.booleanOrNull

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        internal val OFFICIAL_TLDS = setOf("com", "org", "net", "io", "dev", "app", "ai", "co")

        internal val BLOCKED_WRAPPER_PREFIXES = listOf(
            "ai.smithery/",
            "ai.agentapihub/",
            "ai.agentapigate/",
            "com.thenextgennexus/",
            "com.insightfulpipe/",
            "com.a2awire/",
            "app.tuper/",
            "app.universalmcp/",
            "io.github.pipeworx-io/"
        )

        internal val OFFICIAL_MCP_NAMESPACES = listOf(
            "io.github.github/",
            "com.notion",
            "com.stripe",
            "com.figma",
            "com.supabase",
            "app.linear",
            "com.cloudflare",
            "com.vercel",
            "com.neon",
            "io.github.upstash/",
            "co.huggingface",
            "io.prisma",
            "ai.exa",
            "io.github.firecrawl/",
            "io.github.grafana/",
            "com.postman",
            "com.atlassian",
            "com.paypal",
            "com.apify",
            "com.webflow",
            "com.zapier",
            "com.amplitude",
            "io.github.algolia/"
        )

        fun defaultDiscoveryClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
