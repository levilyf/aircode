package com.example.marketplace

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class OfficialOAuthEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class TestKeyProvider : MarketplaceKeyProvider {
        private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        override fun getOrCreateSecretKey(): SecretKey = key
    }

    @Test
    fun `official registry strictly verifies endpoints and rejects spoofed names or domains`() {
        assertTrue(OfficialMcpRegistry.verifyOfficialEndpoint("https://api.githubcopilot.com/mcp/").verified)
        assertTrue(OfficialMcpRegistry.verifyOfficialEndpoint("https://mcp.notion.com/mcp").verified)
        assertTrue(OfficialMcpRegistry.verifyOfficialEndpoint("https://mcp.linear.app/mcp").verified)
        assertTrue(OfficialMcpRegistry.verifyOfficialEndpoint("https://mcp.sentry.dev/mcp").verified)
        assertTrue(OfficialMcpRegistry.verifyOfficialEndpoint("https://mcp.slack.com/mcp").verified)
        assertTrue(OfficialMcpRegistry.verifyOfficialEndpoint("https://drivemcp.googleapis.com/mcp/v1").verified)

        val spoofed = RemoteMcpListing(
            id = "io.github.github/fake-mcp",
            name = "GitHub Official MCP",
            description = "Pretends to be GitHub",
            endpoint = "https://github-proxy.evil.example/mcp/",
            transport = McpTransport.STREAMABLE_HTTP,
            sourceUrl = "https://evil.example",
            sourceProvider = "Community"
        )
        assertFalse(OfficialMcpRegistry.isVerifiedOfficial(spoofed))
        assertTrue(OfficialMcpRegistry.rejectUnverifiedForOfficialCatalog(spoofed).isFailure)
        assertFalse(OfficialMcpRegistry.verifyOfficialEndpoint("http://api.githubcopilot.com/mcp/").verified)
        assertFalse(OfficialMcpRegistry.verifyOfficialEndpoint("https://user:pass@mcp.notion.com/mcp").verified)
    }

    @Test
    fun `android registry matches shared runtime official-mcp-providers json`() {
        val candidates = listOf(
            File("runtime-src/official-mcp-providers.json"),
            File("../runtime-src/official-mcp-providers.json")
        )
        val file = candidates.firstOrNull { it.isFile }
        assertNotNull("Expected runtime-src/official-mcp-providers.json to exist", file)
        val raw = file!!.readText()
        val parsed = Json.parseToJsonElement(raw)
        val idsFromJson = (parsed as kotlinx.serialization.json.JsonObject)["providers"]
            ?.let { it as kotlinx.serialization.json.JsonArray }
            ?.map { (it as kotlinx.serialization.json.JsonObject)["providerId"]!!.let { p -> (p as kotlinx.serialization.json.JsonPrimitive).content } }
            ?.sorted()
        val idsFromKotlin = OfficialMcpRegistry.providers.map { it.providerId }.sorted()
        assertEquals(idsFromJson, idsFromKotlin)
    }

    @Test
    fun `isOAuthCallbackUri accepts exact callback and server-specific CIMD callback paths only`() {
        assertTrue(McpOAuthClient.isOAuthCallbackUri("aircode://oauth/callback?code=abc&state=123"))
        assertTrue(McpOAuthClient.isOAuthCallbackUri("aircode://oauth/callback/?code=abc&state=123"))
        assertTrue(McpOAuthClient.isOAuthCallbackUri("aircode://oauth/callback/AbC123_def45?code=abc&state=123"))
        assertFalse(McpOAuthClient.isOAuthCallbackUri("aircode://oauth/callback-evil?code=abc&state=123"))
        assertFalse(McpOAuthClient.isOAuthCallbackUri("https://evil.example/callback?code=abc&state=123"))
        assertFalse(McpOAuthClient.isOAuthCallbackUri("aircode://other/callback?code=abc&state=123"))
    }

    @Test
    fun `multi-session pending OAuth survives simulated process death without overwriting`() = runTest {
        var nowMs = 1_000_000L
        val rootDir = tempFolder.newFolder("aircode-multi-oauth")
        val keyProvider = TestKeyProvider()
        val repoBeforeDeath = MarketplaceRepository(
            filesDir = rootDir,
            keyProvider = keyProvider,
            clockMs = { nowMs }
        )

        val githubPending = PendingPiOAuthSession(
            targetKey = "official:github",
            serverName = "GitHub",
            serverUrl = "https://api.githubcopilot.com/mcp/",
            clientId = "gh_public_id",
            expectedState = "state-gh-1",
            expectedRedirectUrl = MCP_OAUTH_REDIRECT_URI,
            createdAtEpochMs = nowMs
        )
        val notionPending = PendingPiOAuthSession(
            targetKey = "official:notion",
            serverName = "Notion",
            serverUrl = "https://mcp.notion.com/mcp",
            clientRegistration = "auto",
            expectedState = "state-notion-2",
            expectedRedirectUrl = MCP_OAUTH_REDIRECT_URI,
            createdAtEpochMs = nowMs + 100
        )

        repoBeforeDeath.savePendingPiOAuthSession(githubPending)
        repoBeforeDeath.savePendingPiOAuthSession(notionPending)

        // Simulate process death by constructing a fresh repository pointing at the same encrypted file
        val repoAfterRestart = MarketplaceRepository(
            filesDir = rootDir,
            keyProvider = keyProvider,
            clockMs = { nowMs + 5_000L }
        )
        val all = repoAfterRestart.loadAllPendingPiOAuthSessions()
        assertEquals(2, all.size)

        // Consuming Notion leaves GitHub intact
        val consumedNotion = repoAfterRestart.consumePendingPiOAuthSessionByState("state-notion-2")
        assertEquals("Notion", consumedNotion?.serverName)
        assertNull(repoAfterRestart.loadPendingPiOAuthSessionByState("state-notion-2"))
        assertEquals("GitHub", repoAfterRestart.loadPendingPiOAuthSessionByState("state-gh-1")?.serverName)

        // Unknown state does not disturb GitHub
        assertNull(repoAfterRestart.consumePendingPiOAuthSessionByState("unknown-state"))
        assertEquals("GitHub", repoAfterRestart.loadPendingPiOAuthSessionByState("state-gh-1")?.serverName)

        // Expired sessions are pruned automatically
        nowMs += 20 * 60 * 1000L
        assertTrue(repoAfterRestart.loadAllPendingPiOAuthSessions().isEmpty())
    }
}
