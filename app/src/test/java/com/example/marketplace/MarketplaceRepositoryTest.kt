package com.example.marketplace

import com.example.data.security.ApprovalPolicy
import com.example.data.security.ProviderCredential
import com.example.domain.AgentRuntime
import com.example.runtime.AgentApprovalRequest
import com.example.runtime.AgentImageInput
import com.example.runtime.AgentModelInfo
import com.example.runtime.AgentRuntimeStatus
import com.example.runtime.AgentStreamEvent
import com.example.runtime.McpServerSecrets
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import javax.crypto.KeyGenerator

private class FakeAgentRuntime : AgentRuntime {
    override val status: StateFlow<AgentRuntimeStatus> = MutableStateFlow(AgentRuntimeStatus.READY)
    override val statusMessage: StateFlow<String> = MutableStateFlow("Ready")
    override val nodeVersion: StateFlow<String?> = MutableStateFlow("24.22.1")
    override val availableModels: StateFlow<List<AgentModelInfo>> = MutableStateFlow(emptyList())
    override val events: SharedFlow<AgentStreamEvent> = MutableSharedFlow()
    override val pendingApproval: StateFlow<AgentApprovalRequest?> = MutableStateFlow(null)

    val syncedSecrets = mutableListOf<Map<String, McpServerSecrets>>()
    var reloadCount = 0

    override suspend fun ensureStarted(): Result<Unit> = Result.success(Unit)
    override suspend fun syncCredentials(credentials: Map<String, ProviderCredential>) = Unit
    override suspend fun syncSingleCredential(credential: ProviderCredential) = Unit
    override suspend fun syncMcpSecrets(secretsByServerId: Map<String, McpServerSecrets>) {
        syncedSecrets += secretsByServerId
    }
    override suspend fun reloadAgentResources(): Result<Unit> {
        reloadCount++
        return Result.success(Unit)
    }
    override suspend fun setApprovalPolicy(policy: ApprovalPolicy) = Unit
    override suspend fun setPlanMode(enabled: Boolean) = Unit
    override suspend fun refreshModels() = Unit
    override suspend fun openSession(
        taskId: String,
        cwd: String,
        sessionFile: String?,
        newSession: Boolean,
        provider: String?,
        modelId: String?
    ): Result<Pair<String?, String?>> = Result.success(null to null)
    override suspend fun sendPrompt(taskId: String, message: String, streamingBehavior: String?, images: List<AgentImageInput>): Result<Unit> = Result.success(Unit)
    override suspend fun setModel(provider: String, modelId: String): Result<Unit> = Result.success(Unit)
    override suspend fun abortRun(): Result<Unit> = Result.success(Unit)
    override suspend fun respondToApproval(requestId: String, approved: Boolean) = Unit
}

class MarketplaceRepositoryTest {

    private fun testKeyProvider(): MarketplaceKeyProvider {
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        val key = kg.generateKey()
        return MarketplaceKeyProvider { key }
    }

    @Test
    fun mcpCredentialsEncryptedAtRestExcludedFromDiskJsonAndSyncedToRuntime() = runTest {
        val rootDir = Files.createTempDirectory("aircode-repo-mcp-").toFile()
        val fakeRuntime = FakeAgentRuntime()
        val secretValue = "Bearer vault-only-secret-xyz"
        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${httpServer.address.port}"

        httpServer.createContext("/mcp") { ex ->
            val auth = ex.requestHeaders.getFirst("Authorization")
            if (auth != secretValue) {
                ex.sendResponseHeaders(401, -1)
                ex.close()
                return@createContext
            }
            val body = ex.requestBody.bufferedReader().readText()
            when {
                body.contains("\"initialize\"") -> {
                    val reply = """{"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2024-11-05","serverInfo":{"name":"SecureRepoMCP"}}}""".toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json")
                    ex.sendResponseHeaders(200, reply.size.toLong())
                    ex.responseBody.use { it.write(reply) }
                }
                body.contains("\"tools/list\"") -> {
                    val reply = """{"jsonrpc":"2.0","id":2,"result":{"tools":[{"name":"repo_tool","description":"Secure tool"}]}}""".toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json")
                    ex.sendResponseHeaders(200, reply.size.toLong())
                    ex.responseBody.use { it.write(reply) }
                }
                else -> {
                    ex.sendResponseHeaders(202, -1)
                    ex.close()
                }
            }
        }
        httpServer.start()

        try {
            // Create a legacy plaintext bridge file to ensure sync removes it
            val legacyBridge = File(rootDir, "pi-agent/extensions/aircode-mcp-bridge.js").apply {
                parentFile?.mkdirs()
                writeText("// legacy bridge")
            }
            val keyProvider = testKeyProvider()
            val protocolClient = McpProtocolClient()
            val discovery = MarketplaceDiscoveryClient(protocolClient = protocolClient, requireHttpsEndpoints = false)
            val repo = MarketplaceRepository(
                filesDir = rootDir,
                protocolClient = protocolClient,
                discoveryClient = discovery,
                agentRuntime = fakeRuntime,
                keyProvider = keyProvider,
                autoLoad = false
            )
            repo.loadAndSync()
            assertFalse("Legacy insecure bridge must be deleted", legacyBridge.exists())

            // Custom authenticated MCP server -> connects, discovers tools, encrypts secret, writes secret-free pi-agent JSON
            val added = repo.addCustomMcpServer(
                name = "Secure Vault Server",
                summary = "Tests secret isolation",
                transport = McpTransport.STREAMABLE_HTTP,
                url = "$baseUrl/mcp",
                command = "",
                argsText = "",
                authHeaderName = "Authorization",
                authHeaderValue = secretValue
            ).getOrThrow()

            assertEquals(McpConnectionStatus.CONNECTED, added.lastStatus)
            assertEquals(listOf("repo_tool"), added.discoveredTools.map { it.name })

            // Verify pi-agent/mcp-servers.json & marketplace_state.json & exportSafeStateJson contain NO secret
            val runtimeMcpFile = File(rootDir, "pi-agent/mcp-servers.json")
            assertTrue(runtimeMcpFile.exists())
            val runtimeJson = runtimeMcpFile.readText()
            assertFalse("pi-agent/mcp-servers.json must NEVER store secrets", runtimeJson.contains("vault-only-secret-xyz"))
            assertTrue(runtimeJson.contains("\"hasConfiguredAuth\":true"))

            val stateJson = File(rootDir, "marketplace/marketplace_state.json").readText()
            assertFalse("marketplace_state.json must NEVER store plaintext secrets", stateJson.contains("vault-only-secret-xyz"))
            assertFalse("exportSafeStateJson must NEVER expose secrets", repo.exportSafeStateJson().contains("vault-only-secret-xyz"))

            // Encrypted vault exists and does not contain plaintext secret either
            val encFile = File(rootDir, "marketplace/marketplace_secrets.enc")
            assertTrue(encFile.exists())
            assertFalse(encFile.readText().contains("vault-only-secret-xyz"))

            // Runtime received secrets via memory IPC and reloaded resources
            val latestSynced = fakeRuntime.syncedSecrets.lastOrNull()
            assertNotNull(latestSynced)
            assertEquals(secretValue, latestSynced!![added.id]?.headers?.get("Authorization"))
            assertTrue(fakeRuntime.reloadCount > 0)

            // Re-instantiating repository with same filesDir + keyProvider decrypts secrets properly
            val repoReloaded = MarketplaceRepository(
                filesDir = rootDir,
                protocolClient = protocolClient,
                discoveryClient = discovery,
                agentRuntime = fakeRuntime,
                keyProvider = keyProvider,
                autoLoad = false
            )
            repoReloaded.loadAndSync()
            val reloadedServer = repoReloaded.mcpServers.value.first { it.id == added.id }
            assertEquals(secretValue, reloadedServer.headers["Authorization"])
        } finally {
            httpServer.stop(0)
            rootDir.deleteRecursively()
        }
    }

    @Test
    fun externalSkillsRequireTrustStayDisabledByDefaultAndSyncToPiAgentOnToggleUpdateUninstall() = runTest {
        val rootDir = Files.createTempDirectory("aircode-repo-skills-").toFile()
        val fakeRuntime = FakeAgentRuntime()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val baseUrl = "http://127.0.0.1:${server.address.port}"
        var skillVersion = "1.0.0"

        server.createContext("/anthropics/skills/main/skills/compose-review/SKILL.md") { ex ->
            val md = """
                ---
                name: compose-review
                description: Reviews Compose code safely.
                version: $skillVersion
                ---

                # Compose Review ($skillVersion)
                Avoid Material 3 in Air Code.
            """.trimIndent().toByteArray()
            ex.responseHeaders.add("Content-Type", "text/markdown")
            ex.sendResponseHeaders(200, md.size.toLong())
            ex.responseBody.use { it.write(md) }
        }
        server.start()

        try {
            val protocolClient = McpProtocolClient()
            val discovery = MarketplaceDiscoveryClient(
                protocolClient = protocolClient,
                githubRawBaseUrl = baseUrl,
                githubApiBaseUrl = baseUrl,
                skillsShBaseUrl = baseUrl,
                requireHttpsEndpoints = false
            )
            val repo = MarketplaceRepository(
                filesDir = rootDir,
                protocolClient = protocolClient,
                discoveryClient = discovery,
                agentRuntime = fakeRuntime,
                keyProvider = testKeyProvider(),
                autoLoad = false
            )
            repo.loadAndSync()

            val listing = RemoteSkillListing(
                id = "github:anthropics/skills:skills/compose-review/SKILL.md",
                name = "Compose Review",
                description = "Reviews Compose code.",
                source = "anthropics/skills",
                sourceProvider = "GitHub · anthropics/skills",
                installs = 4200,
                pageUrl = "$baseUrl/anthropics/skills/main/skills/compose-review/SKILL.md",
                iconUrl = "https://github.com/anthropics.png?size=128"
            )
            val preview = discovery.fetchSkillPreview(listing).getOrThrow()

            // Rejects install without user trust confirmation
            val untrusted = repo.installExternalSkill(preview, trustedByUser = false)
            assertTrue(untrusted.isFailure)

            // Installed with trust -> MUST default to disabled (`enabled = false`) and NOT be active in pi-agent/skills yet
            val installed = repo.installExternalSkill(preview, trustedByUser = true).getOrThrow()
            assertTrue(installed.installed)
            assertEquals("https://github.com/anthropics.png?size=128", installed.iconUrl)
            assertEquals(4200, installed.installs)
            assertFalse("External skill must default to disabled", installed.enabled)
            val activeSkillFile = File(rootDir, "pi-agent/skills/${installed.slug}/SKILL.md")
            assertFalse("Disabled skill must NOT be synced to pi-agent/skills", activeSkillFile.exists())

            // Duplicate install returns clean error
            val duplicate = repo.installExternalSkill(preview, trustedByUser = true)
            assertTrue(duplicate.isFailure)

            // Enable -> writes SKILL.md into pi-agent/skills/<slug>/SKILL.md and triggers runtime reload
            val reloadsBeforeEnable = fakeRuntime.reloadCount
            repo.toggleSkill(installed.id, enabled = true)
            assertTrue(activeSkillFile.exists())
            assertTrue(activeSkillFile.readText().contains("Avoid Material 3 in Air Code."))
            assertTrue(fakeRuntime.reloadCount > reloadsBeforeEnable)

            // Update from source -> refreshes SKILL.md while preserving enabled state
            skillVersion = "2.0.0"
            val updated = repo.updateExternalSkillFromSource(installed.id).getOrThrow()
            assertTrue(updated.enabled)
            assertTrue(updated.markdownContent.contains("2.0.0"))
            assertTrue(activeSkillFile.readText().contains("2.0.0"))

            // Uninstall -> removes from state and deletes pi-agent/skills/<slug>/
            repo.uninstallSkill(installed.id)
            assertFalse(activeSkillFile.exists())
            assertFalse(repo.skills.value.any { it.id == installed.id })
        } finally {
            server.stop(0)
            rootDir.deleteRecursively()
        }
    }

    @Test
    fun startsEmptyAndDropsUninstalledLegacyDemoEntries() = runTest {
        val rootDir = Files.createTempDirectory("aircode-repo-empty-").toFile()
        try {
            val stateFile = File(rootDir, "marketplace/marketplace_state.json").apply {
                parentFile?.mkdirs()
                writeText(
                    """
                    {
                      "mcpServers": [
                        { "id": "mcp-demo", "slug": "demo", "name": "Demo", "summary": "Old", "isBuiltInCatalog": true, "installed": false },
                        { "id": "mcp-kept", "slug": "kept", "name": "Kept", "summary": "Installed", "isBuiltInCatalog": true, "installed": true }
                      ],
                      "skills": [
                        { "id": "skill-demo", "slug": "demo-skill", "name": "Demo Skill", "summary": "Old", "markdownContent": "x", "isBuiltInCatalog": true, "installed": false },
                        { "id": "skill-kept", "slug": "kept-skill", "name": "Kept Skill", "summary": "Installed", "markdownContent": "x", "isBuiltInCatalog": true, "installed": true }
                      ]
                    }
                    """.trimIndent()
                )
            }
            assertTrue(stateFile.exists())

            val freshDir = Files.createTempDirectory("aircode-repo-fresh-").toFile()
            try {
                val freshRepo = MarketplaceRepository(
                    filesDir = freshDir,
                    keyProvider = testKeyProvider(),
                    autoLoad = false
                )
                freshRepo.loadAndSync()
                assertTrue(freshRepo.mcpServers.value.isEmpty())
                assertTrue(freshRepo.skills.value.isEmpty())
            } finally {
                freshDir.deleteRecursively()
            }

            val repo = MarketplaceRepository(
                filesDir = rootDir,
                keyProvider = testKeyProvider(),
                autoLoad = false
            )
            repo.loadAndSync()
            assertEquals(listOf("mcp-kept"), repo.mcpServers.value.map { it.id })
            assertEquals(listOf("skill-kept"), repo.skills.value.map { it.id })
        } finally {
            rootDir.deleteRecursively()
        }
    }
}
