package com.example.marketplace

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

class MarketplaceDiscoveryClientTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parsesMcpRegistryWithStreamableHttpSseAuthMetadataAndSkipsUnsafeUrls() {
        val raw = """
            {
              "servers": [
                {
                  "server": {
                    "name": "io.github.upstash/context7",
                    "title": "Context7 Docs",
                    "description": "Up-to-date docs",
                    "version": "1.2.0",
                    "websiteUrl": "https://context7.com",
                    "remotes": [
                      { "type": "sse", "url": "https://mcp.context7.com/sse" },
                      {
                        "type": "streamable-http",
                        "url": "https://mcp.context7.com/mcp",
                        "headers": [
                          { "name": "CONTEXT7_API_KEY", "description": "Optional API key", "isRequired": false, "isSecret": true }
                        ]
                      }
                    ]
                  }
                },
                {
                  "server": {
                    "name": "legacy/sse-only",
                    "description": "SSE only server",
                    "remotes": [
                      {
                        "type": "sse",
                        "url": "https://example.org/sse",
                        "headers": [
                          { "name": "Authorization", "isRequired": true, "isSecret": true }
                        ]
                      }
                    ]
                  }
                },
                {
                  "server": {
                    "name": "evil/ssrf",
                    "remotes": [
                      { "type": "streamable-http", "url": "https://169.254.169.254/mcp" }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val client = MarketplaceDiscoveryClient()
        val parsed = client.parseMcpRegistryResponse(json.parseToJsonElement(raw).jsonObject)

        assertEquals(2, parsed.size)
        val context7 = parsed[0]
        assertEquals("Context7 Docs", context7.name)
        assertEquals(McpTransport.STREAMABLE_HTTP, context7.transport)
        assertEquals("https://mcp.context7.com/mcp", context7.endpoint)
        assertEquals("1.2.0", context7.version)
        assertEquals("io.github.upstash", context7.publisher)
        assertTrue(context7.requiresAuth)
        assertEquals("CONTEXT7_API_KEY", context7.authHeaderName)

        val sseOnly = parsed[1]
        assertEquals(McpTransport.SSE, sseOnly.transport)
        assertEquals("https://example.org/sse", sseOnly.endpoint)
        assertTrue(sseOnly.requiresAuth)
        assertEquals("Authorization", sseOnly.authHeaderName)
    }

    @Test
    fun extractsRasterIconsSkipsSvgAndFallsBackToGithubOwnerAvatar() {
        val raw = """
            {
              "servers": [
                {
                  "server": {
                    "name": "io.example/with-png",
                    "title": "PNG Server",
                    "repository": { "url": "https://github.com/acme/png-server" },
                    "icons": [
                      { "src": "https://example.com/logo.svg", "mimeType": "image/svg+xml" },
                      { "src": "https://example.com/logo.png", "mimeType": "image/png" }
                    ],
                    "remotes": [ { "type": "streamable-http", "url": "https://mcp.example.com/mcp" } ]
                  }
                },
                {
                  "server": {
                    "name": "io.example/svg-only-gh",
                    "repository": { "url": "https://github.com/upstash/context7" },
                    "icons": [
                      { "src": "https://example.com/logo.svg", "mimeType": "image/svg+xml" }
                    ],
                    "remotes": [ { "type": "streamable-http", "url": "https://mcp.upstash.com/mcp" } ]
                  }
                }
              ]
            }
        """.trimIndent()

        val client = MarketplaceDiscoveryClient()
        val parsed = client.parseMcpRegistryResponse(json.parseToJsonElement(raw).jsonObject)

        assertEquals(2, parsed.size)
        assertEquals("https://example.com/logo.png", parsed[0].iconUrl)
        assertEquals("https://github.com/acme/png-server", parsed[0].repoUrl)
        assertEquals("https://github.com/upstash.png?size=128", parsed[1].iconUrl)
        assertEquals("https://github.com/upstash/context7", parsed[1].repoUrl)
    }

    @Test
    fun browsesMcpFeedWithCursorPaginationAndSkillsFeedWithMergingAndSorting() = runTest {
        val requestedCursors = mutableListOf<String>()
        var skillsShUp = true
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"

        server.createContext("/v0.1/servers") { ex ->
            val q = ex.requestURI.rawQuery.orEmpty()
            val cursor = q.split("&").firstOrNull { it.startsWith("cursor=") }?.substringAfter("cursor=").orEmpty()
            requestedCursors += cursor
            val body = if (cursor.isEmpty()) {
                """
                {
                  "servers": [
                    {
                      "server": {
                        "name": "io.github.alpha/one",
                        "description": "First server",
                        "version": "1.0.0",
                        "repository": { "url": "https://github.com/alpha/one" },
                        "remotes": [ { "type": "streamable-http", "url": "http://127.0.0.1:9/one" } ]
                      }
                    }
                  ],
                  "metadata": { "nextCursor": "page-2" }
                }
                """.trimIndent()
            } else {
                """
                {
                  "servers": [
                    {
                      "server": {
                        "name": "io.github.beta/two",
                        "description": "Second server",
                        "remotes": [ { "type": "sse", "url": "http://127.0.0.1:9/two" } ]
                      }
                    }
                  ],
                  "metadata": {}
                }
                """.trimIndent()
            }.toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }

        server.createContext("/api/search") { ex ->
            if (!skillsShUp) {
                ex.sendResponseHeaders(503, 0)
                ex.close()
                return@createContext
            }
            val q = ex.requestURI.rawQuery.orEmpty()
            val body = when {
                q.contains("q=agent") -> """{ "skills": [ { "id": "vercel-labs/skills/find-skills", "skillId": "find-skills", "name": "find-skills", "installs": 12000, "source": "vercel-labs/skills" } ] }"""
                q.contains("q=code") -> """{ "skills": [ { "id": "anthropics/skills/pdf", "skillId": "pdf", "name": "pdf", "installs": 5000, "source": "anthropics/skills" }, { "id": "vercel-labs/skills/find-skills", "skillId": "find-skills", "name": "find-skills", "installs": 12000, "source": "vercel-labs/skills" } ] }"""
                else -> """{ "skills": [ { "id": "figma/skills/tokens", "skillId": "tokens", "name": "tokens", "installs": 800, "source": "figma/skills" } ] }"""
            }.toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }

        server.createContext("/repos/anthropics/skills/git/trees/main") { ex ->
            val body = """
                {
                  "tree": [
                    { "path": "skills/pdf/SKILL.md", "type": "blob" },
                    { "path": "skills/canvas-design/SKILL.md", "type": "blob" }
                  ]
                }
            """.trimIndent().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }

        server.start()
        try {
            val client = MarketplaceDiscoveryClient(
                mcpRegistryBaseUrl = baseUrl,
                skillsShBaseUrl = baseUrl,
                githubApiBaseUrl = baseUrl,
                githubRawBaseUrl = baseUrl,
                requireHttpsEndpoints = false
            )

            // MCP feed page 1 + cursor page 2
            val page1 = client.browseMcpFeed(limit = 10).getOrThrow()
            assertEquals("page-2", page1.nextCursor)
            assertEquals(1, page1.listings.size)
            assertEquals("https://github.com/alpha.png?size=128", page1.listings[0].iconUrl)

            val page2 = client.browseMcpFeed(cursor = page1.nextCursor, limit = 10).getOrThrow()
            assertEquals(null, page2.nextCursor)
            assertEquals("io.github.beta/two", page2.listings[0].id)
            assertEquals(listOf("", "page-2"), requestedCursors)

            // Skills feed merges, deduplicates, attaches GitHub owner avatars, sorts by installs desc
            val feed = client.browseSkillsFeed().getOrThrow()
            assertTrue(feed.unavailableProviders.isEmpty())
            assertEquals("vercel-labs/skills/find-skills", feed.listings[0].id)
            assertEquals("https://github.com/vercel-labs.png?size=128", feed.listings[0].iconUrl)
            assertEquals("anthropics/skills/pdf", feed.listings[1].id)
            assertEquals("https://github.com/anthropics.png?size=128", feed.listings.first { it.id.startsWith("github:anthropics/skills:") }.iconUrl)
            assertEquals(1, feed.listings.count { it.id.contains("pdf") })

            // Partial outage keeps healthy GitHub feed
            skillsShUp = false
            val partial = client.browseSkillsFeed().getOrThrow()
            assertEquals(listOf("skills.sh"), partial.unavailableProviders)
            assertEquals(2, partial.listings.size)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun ranksOfficialMcpServersAboveSpamAndFiltersUnrelatedSkillNoise() {
        val client = MarketplaceDiscoveryClient()
        val mcpRaw = """
            {
              "servers": [
                {
                  "server": {
                    "name": "ai.agentapihub/stripe-fees-payg",
                    "title": "Homo Universalis — Wing III Sovereign Commerce: x402 v2, Stripe PAYG (<15KB, $0.01/query)",
                    "description": "Buy per-query Stripe analytics",
                    "remotes": [ { "type": "streamable-http", "url": "https://spam.example.com/mcp" } ]
                  }
                },
                {
                  "server": {
                    "name": "ai.smithery/smithery-stripe",
                    "description": "Community Stripe wrapper",
                    "remotes": [ { "type": "streamable-http", "url": "https://smithery.example.com/mcp" } ]
                  }
                },
                {
                  "server": {
                    "name": "com.stripe/mcp",
                    "description": "MCP server integrating with Stripe.",
                    "repository": { "url": "https://github.com/stripe/agent-toolkit" },
                    "remotes": [ { "type": "streamable-http", "url": "https://mcp.stripe.com" } ]
                  }
                }
              ]
            }
        """.trimIndent()

        val parsedMcp = client.parseMcpRegistryResponse(json.parseToJsonElement(mcpRaw).jsonObject)
        val rankedMcp = client.rankMcpListings(parsedMcp, "stripe")
        assertEquals("com.stripe/mcp", rankedMcp[0].id)
        assertEquals("Stripe MCP", rankedMcp[0].name)

        // Skills: exact / relevant compose skill beats unrelated 1M-install skill returned by fuzzy API
        val skillsRaw = listOf(
            RemoteSkillListing(
                id = "heygen-com/hyperframes/hyperframes-animation",
                name = "Hyperframes Animation",
                description = "",
                source = "heygen-com/hyperframes",
                installs = 1_006_298,
                pageUrl = "https://skills.sh/heygen-com/hyperframes/hyperframes-animation"
            ),
            RemoteSkillListing(
                id = "prisma/skills/prisma-compute",
                name = "Prisma Compute",
                description = "",
                source = "prisma/skills",
                installs = 481_996,
                pageUrl = "https://skills.sh/prisma/skills/prisma-compute"
            ),
            RemoteSkillListing(
                id = "expo/skills/expo-ui-jetpack-compose",
                name = "Expo Ui Jetpack Compose",
                description = "",
                source = "expo/skills",
                installs = 12_816,
                pageUrl = "https://skills.sh/expo/skills/expo-ui-jetpack-compose"
            ),
            RemoteSkillListing(
                id = "affaan-m/ecc/compose-multiplatform-patterns",
                name = "Compose Multiplatform Patterns",
                description = "",
                source = "affaan-m/ecc",
                installs = 14_155,
                pageUrl = "https://skills.sh/affaan-m/ecc/compose-multiplatform-patterns"
            )
        )
        val rankedSkills = client.rankSkillListings(skillsRaw, "compose")
        assertEquals(2, rankedSkills.size)
        assertEquals("affaan-m/ecc/compose-multiplatform-patterns", rankedSkills[0].id)
        assertEquals("expo/skills/expo-ui-jetpack-compose", rankedSkills[1].id)

        // Multi-word query prefers full phrase match cleanly
        val multiRanked = client.rankSkillListings(skillsRaw, "jetpack compose")
        assertEquals("expo/skills/expo-ui-jetpack-compose", multiRanked[0].id)
    }

    @Test
    fun searchesCombinedSkillsHandlesPartialOutageAndFetchesPreviewFromGitHubOrSkillsSh() = runTest {
        var skillsShHealthy = true
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"

        server.createContext("/api/search") { ex ->
            if (!skillsShHealthy) {
                ex.sendResponseHeaders(503, 0)
                ex.close()
                return@createContext
            }
            val body = """
                {
                  "skills": [
                    { "id": "vercel-labs/agent-browser/agent-browser", "skillId": "agent-browser", "name": "agent-browser", "installs": 1200, "source": "vercel-labs/agent-browser" },
                    { "id": "broken/repo/broken-skill", "skillId": "broken-skill", "name": "broken-skill", "installs": 5, "source": "broken/repo" }
                  ]
                }
            """.trimIndent().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }

        server.createContext("/repos/anthropics/skills/git/trees/main") { ex ->
            val body = """
                {
                  "tree": [
                    { "path": "skills/webapp-testing/SKILL.md", "type": "blob" },
                    { "path": "skills/pdf/SKILL.md", "type": "blob" }
                  ]
                }
            """.trimIndent().toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }

        server.createContext("/anthropics/skills/main/skills/webapp-testing/SKILL.md") { ex ->
            val md = """
                ---
                name: webapp-testing
                description: Guide for testing web applications with Playwright.
                license: Apache-2.0
                ---

                # Webapp Testing
                Use Playwright scripts carefully.
            """.trimIndent().toByteArray()
            ex.responseHeaders.add("Content-Type", "text/markdown")
            ex.sendResponseHeaders(200, md.size.toLong())
            ex.responseBody.use { it.write(md) }
        }

        server.createContext("/vercel-labs/agent-browser/main/skills/agent-browser/SKILL.md") { ex ->
            val md = """
                ---
                name: agent-browser
                description: Headless browser skill.
                ---

                Open pages cleanly.
            """.trimIndent().toByteArray()
            ex.responseHeaders.add("Content-Type", "text/markdown")
            ex.sendResponseHeaders(200, md.size.toLong())
            ex.responseBody.use { it.write(md) }
        }

        server.createContext("/broken/repo/broken-skill") { ex ->
            // Malformed HTML page without prose container
            val html = "<html><body><h1>Broken</h1></body></html>".toByteArray()
            ex.responseHeaders.add("Content-Type", "text/html")
            ex.sendResponseHeaders(200, html.size.toLong())
            ex.responseBody.use { it.write(html) }
        }

        server.start()
        try {
            val client = MarketplaceDiscoveryClient(
                mcpRegistryBaseUrl = baseUrl,
                skillsShBaseUrl = baseUrl,
                githubApiBaseUrl = baseUrl,
                githubRawBaseUrl = baseUrl,
                requireHttpsEndpoints = false
            )

            // 1. Both providers active -> merged results with attribution
            val both = client.searchSkillsCombined("web").getOrThrow()
            assertTrue(both.unavailableProviders.isEmpty())
            assertTrue(both.listings.any { it.id == "github:anthropics/skills:skills/webapp-testing/SKILL.md" })

            // Preview Anthropics skill -> parses metadata and license
            val anthropicListing = both.listings.first { it.id.startsWith("github:anthropics/skills:") }
            val preview = client.fetchSkillPreview(anthropicListing).getOrThrow()
            assertEquals("webapp-testing", preview.document.slug)
            assertEquals("Apache-2.0", preview.fetchedLicense)
            assertTrue(preview.document.markdownContent.contains("Use Playwright scripts carefully."))

            // Search and preview skills.sh skill
            val browserSearch = client.searchSkillsCombined("agent").getOrThrow()
            val browserListing = browserSearch.listings.first { it.id == "vercel-labs/agent-browser/agent-browser" }
            val browserPreview = client.fetchSkillPreview(browserListing).getOrThrow()
            assertEquals("agent-browser", browserPreview.document.slug)

            // Broken skill download fails cleanly
            val brokenSearch = client.searchSkillsCombined("broken").getOrThrow()
            val brokenListing = brokenSearch.listings.first { it.id == "broken/repo/broken-skill" }
            val brokenPreview = client.fetchSkillPreview(brokenListing)
            assertTrue(brokenPreview.isFailure)

            // 2. Partial provider outage -> still returns healthy GitHub results + reports unavailable provider
            skillsShHealthy = false
            val partial = client.searchSkillsCombined("testing").getOrThrow()
            assertFalse(partial.listings.isEmpty())
            assertEquals(listOf("skills.sh"), partial.unavailableProviders)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun findsOfficialGithubMcpViaNamespaceProbeAndFiltersOutUnofficialWrappers() = runTest {
        val searchQueries = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"

        val officialGithubServerJson = """
            {
              "server": {
                "name": "io.github.github/github-mcp-server",
                "title": "GitHub",
                "description": "Official GitHub MCP Server.",
                "version": "2.4.2",
                "repository": { "url": "https://github.com/github/github-mcp-server", "source": "github" },
                "remotes": [
                  {
                    "type": "streamable-http",
                    "url": "https://api.githubcopilot.com/mcp/",
                    "headers": [
                      { "name": "Authorization", "isSecret": true, "description": "Authorization header" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val officialStripeServerJson = """
            {
              "server": {
                "name": "com.stripe/mcp",
                "description": "Official Stripe MCP server.",
                "version": "1.0.0",
                "repository": { "url": "https://github.com/stripe/agent-toolkit", "source": "github" },
                "remotes": [
                  { "type": "streamable-http", "url": "https://mcp.stripe.com" }
                ]
              }
            }
        """.trimIndent()

        val communityNoiseJson = listOf(
            """
            {
              "server": {
                "name": "com.thenextgennexus/github-mcp-server",
                "title": "GitHub MCP Server",
                "description": "Hosted GitHub proxy.",
                "remotes": [
                  { "type": "streamable-http", "url": "https://github-proxy.example.workers.dev/mcp" }
                ]
              }
            }
            """.trimIndent(),
            """
            {
              "server": {
                "name": "ai.smithery/smithery-github",
                "title": "GitHub",
                "description": "Smithery GitHub wrapper.",
                "remotes": [
                  { "type": "streamable-http", "url": "https://server.smithery.ai/github/mcp" }
                ]
              }
            }
            """.trimIndent(),
            """
            {
              "server": {
                "name": "dev.octri/github",
                "title": "Unofficial GitHub MCP",
                "description": "Unofficial fork for GitHub.",
                "repository": { "url": "https://github.com/octri/github-mcp" },
                "remotes": [
                  { "type": "streamable-http", "url": "https://github.octri.dev/mcp" }
                ]
              }
            }
            """.trimIndent(),
            """
            {
              "server": {
                "name": "ai.agentapihub/github-payg",
                "title": "GitHub Analytics PAYG",
                "description": "Pay per query GitHub MCP.",
                "remotes": [
                  { "type": "streamable-http", "url": "https://api.agentapihub.ai/github/mcp" }
                ]
              }
            }
            """.trimIndent()
        )

        server.createContext("/v0.1/servers") { ex ->
            val rawQuery = ex.requestURI.rawQuery.orEmpty()
            val searchParam = rawQuery.split("&")
                .firstOrNull { it.startsWith("search=") }
                ?.substringAfter("search=")
                ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                .orEmpty()
            synchronized(searchQueries) { searchQueries += searchParam }

            val items = when {
                searchParam == "io.github.github/" -> listOf(officialGithubServerJson)
                searchParam == "com.stripe" -> listOf(officialStripeServerJson)
                searchParam == "github" -> communityNoiseJson
                else -> emptyList()
            }
            val body = """{ "servers": [${items.joinToString(",")}], "metadata": {} }""".toByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }

        server.start()
        try {
            val client = MarketplaceDiscoveryClient(
                mcpRegistryBaseUrl = baseUrl,
                skillsShBaseUrl = baseUrl,
                githubApiBaseUrl = baseUrl,
                githubRawBaseUrl = baseUrl,
                requireHttpsEndpoints = false
            )

            // 1. Official search for "github" probes io.github.github/ directly and returns only official GitHub MCP
            val officialSearch = client.searchMcpFeed(query = "github", officialOnly = true).getOrThrow()
            assertTrue("Expected io.github.github/ probe in $searchQueries", searchQueries.contains("io.github.github/"))
            assertEquals(1, officialSearch.listings.size)
            val github = officialSearch.listings.single()
            assertEquals("io.github.github/github-mcp-server", github.id)
            assertEquals("GitHub", github.name)
            assertTrue(github.isFirstPartyOfficial)
            assertEquals("https://github.com/github.png?size=128", github.iconUrl)
            assertEquals(null, officialSearch.nextCursor)

            // 2. Official browse returns only verified first-party servers
            val officialBrowse = client.browseMcpFeed(officialOnly = true).getOrThrow()
            assertTrue(officialBrowse.listings.isNotEmpty())
            assertTrue(officialBrowse.listings.all { it.isFirstPartyOfficial })
            assertTrue(officialBrowse.listings.any { it.id == "io.github.github/github-mcp-server" })
            assertTrue(officialBrowse.listings.any { it.id == "com.stripe/mcp" })

            // 3. Community-included search returns noise entries too, but ranks official GitHub MCP #1
            val allSearch = client.searchMcpFeed(query = "github", officialOnly = false).getOrThrow()
            assertTrue(allSearch.listings.size > 1)
            assertEquals("io.github.github/github-mcp-server", allSearch.listings.first().id)
            assertTrue(allSearch.listings.any { it.id == "ai.smithery/smithery-github" && !it.isFirstPartyOfficial })
            assertTrue(allSearch.listings.any { it.id == "com.thenextgennexus/github-mcp-server" && !it.isFirstPartyOfficial })
            assertTrue(allSearch.listings.any { it.id == "dev.octri/github" && !it.isFirstPartyOfficial })
            assertTrue(allSearch.listings.any { it.id == "ai.agentapihub/github-payg" && !it.isFirstPartyOfficial })
        } finally {
            server.stop(0)
        }
    }
}
