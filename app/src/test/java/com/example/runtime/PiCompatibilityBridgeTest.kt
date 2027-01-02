package com.example.runtime

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AgentTaskEntity
import com.example.data.local.AirCodeDatabase
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.local.TimelineRole
import com.example.data.security.KeystoreVault
import com.example.data.security.ProviderCredential
import com.example.data.security.SettingsRepository
import com.example.data.security.ThemeMode
import com.example.domain.AgentCoordinator
import com.example.workspace.GitDiffEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.KeyGenerator

private class CompatMockHost(
    private val ipcInfoFile: File,
    private val token: String,
    private val onExit: (Int) -> Unit,
    private val onCommand: CompatMockHost.(JsonObject) -> Unit
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
    @Volatile
    private var clientSocket: Socket? = null
    @Volatile
    private var writer: BufferedWriter? = null
    @Volatile
    private var stopped = false
    private val connectedLatch = CountDownLatch(1)
    val receivedObjects = CopyOnWriteArrayList<JsonObject>()

    val port: Int get() = serverSocket.localPort

    fun start() {
        ipcInfoFile.writeText(
            buildJsonObject {
                put("port", port)
                put("token", token)
            }.toString()
        )
        Thread(
            {
                try {
                    val sock = serverSocket.accept()
                    clientSocket = sock
                    writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
                    connectedLatch.countDown()
                    val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                    while (!stopped) {
                        val line = reader.readLine() ?: break
                        val obj = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull() ?: continue
                        receivedObjects += obj
                        onCommand(obj)
                    }
                } catch (_: Throwable) {
                }
            },
            "compat-mock-host"
        ).apply {
            isDaemon = true
            start()
        }
    }

    fun awaitConnected(timeoutMs: Long = 3_000L): Boolean =
        connectedLatch.await(timeoutMs, TimeUnit.MILLISECONDS)

    @Synchronized
    fun sendRawLine(rawLine: String) {
        val w = writer ?: return
        runCatching {
            w.write(rawLine)
            w.newLine()
            w.flush()
        }
    }

    @Synchronized
    fun sendJson(obj: JsonObject) {
        sendRawLine(obj.toString())
    }

    fun sendSuccessResponse(req: JsonObject, data: JsonObject = buildJsonObject {}) {
        val cmd = req["type"]?.jsonPrimitive?.contentOrNull ?: ""
        val id = req["id"]?.jsonPrimitive?.contentOrNull
        sendJson(
            buildJsonObject {
                put("type", "response")
                put("command", cmd)
                if (id != null) put("id", id)
                put("success", true)
                put("data", data)
            }
        )
    }

    fun stopGracefully(exitCode: Int = 0) {
        stopped = true
        runCatching { clientSocket?.close() }
        runCatching { serverSocket.close() }
        onExit(exitCode)
    }

    fun closeQuietly() {
        stopped = true
        runCatching { clientSocket?.close() }
        runCatching { serverSocket.close() }
    }
}

private class FakeInMemoryKeyVault(context: Context) : KeystoreVault(context) {
    private val map = mutableMapOf(
        "openai" to ProviderCredential(
            providerId = "openai",
            apiKey = "sk-test",
            customHeaders = mapOf("X-Custom-Header" to "abc123"),
            customCompatJson = """{"supportsStore":false}"""
        ),
        "anthropic" to ProviderCredential("anthropic", apiKey = "sk-ant-test")
    )

    override suspend fun getAllCredentials(): Map<String, ProviderCredential> = map.toMap()
    override suspend fun saveCredential(credential: ProviderCredential) {
        map[credential.providerId] = credential
    }
    override suspend fun clearAll() {
        map.clear()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PiCompatibilityBridgeTest {

    private lateinit var context: Context
    private val activeHosts = CopyOnWriteArrayList<CompatMockHost>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "pi-ipc.json").delete()
        File(context.filesDir, "aircode_credentials.enc").delete()
        File(context.filesDir, "pi-agent").deleteRecursively()
        File(context.filesDir, "workspaces").deleteRecursively()
    }

    @After
    fun tearDown() {
        activeHosts.forEach { it.closeQuietly() }
        activeHosts.clear()
        File(context.filesDir, "pi-ipc.json").delete()
        File(context.filesDir, "aircode_credentials.enc").delete()
    }

    private suspend fun waitUntil(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(20)
        }
        assertTrue("Timed out waiting for condition", predicate())
    }

    private fun handleStandardHostCommand(host: CompatMockHost, req: JsonObject): Boolean {
        val cmd = req["type"]?.jsonPrimitive?.contentOrNull ?: return false
        return when (cmd) {
            "auth" -> {
                host.sendSuccessResponse(req, buildJsonObject { put("nodeVersion", "v24.22.1") })
                true
            }
            "get_available_models" -> {
                host.sendSuccessResponse(req, buildJsonObject { put("models", buildJsonArray {}) })
                true
            }
            "set_provider_auth",
            "sync_mcp_secrets",
            "set_approval_policy" -> {
                host.sendSuccessResponse(req)
                true
            }
            "get_thinking_levels" -> {
                host.sendSuccessResponse(req, buildJsonObject {
                    put("thinkingLevel", "medium")
                    put("availableThinkingLevels", buildJsonArray {
                        add(kotlinx.serialization.json.JsonPrimitive("off"))
                        add(kotlinx.serialization.json.JsonPrimitive("medium"))
                    })
                    put("supportsThinking", true)
                })
                true
            }
            "get_extension_commands" -> {
                host.sendSuccessResponse(req, buildJsonObject {
                    put("commands", buildJsonArray {})
                    put("skills", buildJsonArray {})
                    put("shortcuts", buildJsonArray {
                        add(buildJsonObject {
                            put("key", "ctrl+k")
                            put("description", "Custom extension shortcut")
                            put("extensionPath", "/data/ext/demo.mjs")
                        })
                    })
                })
                true
            }
            else -> false
        }
    }

    @Test
    fun expandedProviderCatalogCoversPiBuiltinsAndVaultRoundTripsCustomHeadersAndCompat(): Unit = runBlocking {
        val expectedIds = listOf(
            "anthropic", "openai", "google", "openrouter", "groq", "mistral", "xai", "deepseek",
            "cerebras", "fireworks", "huggingface", "moonshotai", "kimi-coding", "minimax",
            "zai", "xiaomi", "opencode", "cloudflare-ai-gateway", "vercel-ai-gateway", "openai-compatible"
        )
        val actualIds = ModelProvidersCatalog.providers.map { it.id }
        expectedIds.forEach { expected ->
            assertTrue("Missing provider $expected in catalog", expected in actualIds)
        }

        val aesKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val vault = KeystoreVault(context, keyProvider = { aesKey })
        vault.saveCredential(
            ProviderCredential(
                providerId = "moonshotai",
                apiKey = "sk-moonshot-secret",
                baseUrl = "https://custom.moonshot.example/v1",
                customHeaders = mapOf("X-Tenant" to "alpha", "X-Org" to "beta"),
                customCompatJson = """{"supportsStore":false,"maxTokensField":"max_tokens"}"""
            )
        )
        val loaded = vault.getAllCredentials()["moonshotai"]
        assertNotNull(loaded)
        assertEquals("sk-moonshot-secret", loaded!!.apiKey)
        assertEquals(mapOf("X-Tenant" to "alpha", "X-Org" to "beta"), loaded.customHeaders)
        assertTrue(loaded.customCompatJson.contains("supportsStore"))
    }

    @Test
    fun runtimeStopRestartDiagnosticsMalformedJsonlAndTaskSwitchingWorkEndToEnd(): Unit = runBlocking {
        val launchCount = AtomicInteger(0)
        var latestHost: CompatMockHost? = null

        val runtime = EmbeddedAgentRuntime(
            context = context,
            defaultCommandTimeoutMs = 2_000L,
            longCommandTimeoutMs = 5_000L,
            batchWindowMs = 15L,
            customHostLauncher = AgentHostLauncher { ipcInfoFile, _, _, token, onExit ->
                val gen = launchCount.incrementAndGet()
                lateinit var host: CompatMockHost
                host = CompatMockHost(ipcInfoFile, token, onExit) { req ->
                    if (handleStandardHostCommand(this, req)) return@CompatMockHost
                    when (req["type"]?.jsonPrimitive?.contentOrNull) {
                        "open_session" -> {
                            val tid = req["taskId"]?.jsonPrimitive?.contentOrNull ?: ""
                            sendSuccessResponse(req, buildJsonObject {
                                put("sessionId", "sess-$tid-g$gen")
                                put("sessionFile", "/tmp/$tid.jsonl")
                            })
                        }
                        "get_diagnostics" -> {
                            sendSuccessResponse(req, buildJsonObject {
                                put("protocolVersion", 1)
                                put("piVersion", "0.73.1")
                                put("nodeVersion", "v24.22.1")
                                put("pid", 4242)
                                put("isStreaming", false)
                                put("loadedExtensions", buildJsonArray {
                                    add(buildJsonObject {
                                        put("path", "/tmp/ext/sample.mjs")
                                        put("resolvedPath", "/tmp/ext/sample.mjs")
                                        put("toolCount", 1)
                                        put("commandCount", 2)
                                        put("shortcutCount", 1)
                                        put("internal", false)
                                    })
                                })
                                put("disabledExtensions", buildJsonArray {
                                    add(kotlinx.serialization.json.JsonPrimitive("/tmp/ext/disabled.mjs"))
                                })
                                put("extensionErrors", buildJsonArray {
                                    add(kotlinx.serialization.json.JsonPrimitive("broken.mjs: syntax error"))
                                })
                                put("extensionCompatibilityWarnings", buildJsonArray {
                                    add(kotlinx.serialization.json.JsonPrimitive("sample.mjs uses ctx.ui.custom()"))
                                })
                                put("skillDiagnostics", buildJsonArray {
                                    add(kotlinx.serialization.json.JsonPrimitive("collision: helper"))
                                })
                                put("mcpDiagnostics", buildJsonArray {
                                    add(kotlinx.serialization.json.JsonPrimitive("mcp-servers.json: invalid entry"))
                                })
                                put("settingsErrors", buildJsonArray {
                                    add(kotlinx.serialization.json.JsonPrimitive("settings.json parse warning"))
                                })
                            })
                        }
                        "get_settings" -> {
                            sendSuccessResponse(req, buildJsonObject {
                                put("compaction", buildJsonObject {
                                    put("enabled", false)
                                    put("reserveTokens", 8192)
                                    put("keepRecentTokens", 10240)
                                })
                            })
                        }
                        "update_settings" -> {
                            sendSuccessResponse(req, buildJsonObject {
                                put("compaction", req["compaction"]?.jsonObject ?: buildJsonObject {})
                            })
                        }
                        "set_extension_enabled" -> {
                            sendSuccessResponse(req, buildJsonObject { put("enabled", req["enabled"]?.jsonPrimitive?.booleanOrNull ?: true) })
                        }
                        "shutdown" -> {
                            sendSuccessResponse(req, buildJsonObject { put("shuttingDown", true) })
                            host.stopGracefully(0)
                        }
                    }
                }
                latestHost = host
                activeHosts += host
                host.start()
            }
        )

        val collectedEvents = CopyOnWriteArrayList<AgentStreamEvent>()
        val collectJob = launch { runtime.events.collect { collectedEvents += it } }
        delay(20)

        try {
            runtime.ensureStarted().getOrThrow()
            assertEquals(1, launchCount.get())
            assertEquals(AgentRuntimeStatus.READY, runtime.status.value)

            // Sync credentials forwarding customHeaders and customCompat
            runtime.syncCredentials(
                mapOf(
                    "openai" to ProviderCredential(
                        providerId = "openai",
                        apiKey = "sk-test",
                        customHeaders = mapOf("X-Custom-Header" to "val"),
                        customCompatJson = """{"supportsStore":false}"""
                    )
                )
            )
            val authReq = latestHost!!.receivedObjects.lastOrNull {
                it["type"]?.jsonPrimitive?.contentOrNull == "set_provider_auth"
            }
            assertNotNull(authReq)
            assertEquals("val", authReq!!["customHeaders"]?.jsonObject?.get("X-Custom-Header")?.jsonPrimitive?.contentOrNull)
            assertEquals(false, authReq["customCompat"]?.jsonObject?.get("supportsStore")?.jsonPrimitive?.booleanOrNull)

            // Switching tasks reuses the single running Node host (launchCount remains 1)
            runtime.openSession("t-1", "/tmp", null, true, "openai", "gpt-4.1").getOrThrow()
            runtime.openSession("t-2", "/tmp", null, true, "openai", "gpt-4.1").getOrThrow()
            assertEquals(1, launchCount.get())

            // Malformed incoming JSONL emits RuntimeError rather than silently dropping
            latestHost!!.sendRawLine("{corrupt-json-line")
            waitUntil {
                collectedEvents.any { it is AgentStreamEvent.RuntimeError && it.error.contains("Malformed JSONL") }
            }

            // Diagnostics IPC round-trip
            val diag = runtime.getDiagnostics().getOrThrow()
            assertEquals("0.73.1", diag["piVersion"]?.jsonPrimitive?.contentOrNull)
            assertEquals(4242, diag["pid"]?.jsonPrimitive?.intOrNull)

            // Settings & extension enable round-trip
            val piSettings = runtime.getPiSettings().getOrThrow()
            assertEquals(8192, piSettings["compaction"]?.jsonObject?.get("reserveTokens")?.jsonPrimitive?.intOrNull)
            assertTrue(runtime.setExtensionEnabled("/tmp/ext/sample.mjs", false).isSuccess)

            // Graceful shutdown transitions READY -> STOPPING -> STOPPED without ERROR
            runtime.stopRuntime().getOrThrow()
            assertEquals(AgentRuntimeStatus.STOPPED, runtime.status.value)
            assertFalse(collectedEvents.any { it is AgentStreamEvent.RuntimeError && it.error.contains("exited unexpectedly") })

            // Clean restart on next ensureStarted()
            runtime.ensureStarted().getOrThrow()
            assertEquals(2, launchCount.get())
            assertEquals(AgentRuntimeStatus.READY, runtime.status.value)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun coordinatorHandlesUsageNullableCostEditorBridgeThemeCycleModelDiagnosticsAndBootRecovery(): Unit = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AirCodeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val workspaceDir = File(context.cacheDir, "coord-compat-${System.nanoTime()}").apply { mkdirs() }
        val settingsRepo = SettingsRepository(context)
        val launchCount = AtomicInteger(0)

        // Pre-seed a stale RUNNING task from an interrupted Android session before creating AgentCoordinator
        val project = ProjectEntity(id = "p-compat", name = "Compat", rootPath = workspaceDir.absolutePath)
        db.projectDao().upsert(project)
        db.agentTaskDao().upsert(
            AgentTaskEntity(
                id = "stale-task-1",
                projectId = project.id,
                agentSessionId = "sess-stale",
                agentSessionFilePath = "/tmp/stale-task-1.jsonl",
                title = "Interrupted task",
                status = TaskStatus.RUNNING,
                providerId = "openai",
                modelId = "gpt-4.1"
            )
        )

        var activeHost: CompatMockHost? = null
        val runtime = EmbeddedAgentRuntime(
            context = context,
            defaultCommandTimeoutMs = 2_000L,
            longCommandTimeoutMs = 5_000L,
            batchWindowMs = 15L,
            customHostLauncher = AgentHostLauncher { ipcInfoFile, _, _, token, onExit ->
                launchCount.incrementAndGet()
                val host = CompatMockHost(ipcInfoFile, token, onExit) { req ->
                    if (handleStandardHostCommand(this, req)) return@CompatMockHost
                    when (req["type"]?.jsonPrimitive?.contentOrNull) {
                        "open_session" -> {
                            sendSuccessResponse(req, buildJsonObject {
                                put("sessionId", "sess-live")
                                put("sessionFile", "/tmp/live.jsonl")
                            })
                        }
                        "get_messages" -> {
                            sendSuccessResponse(req, buildJsonObject {
                                put("messages", buildJsonArray {
                                    add(buildJsonObject {
                                        put("role", "assistant")
                                        put("usage", buildJsonObject {
                                            put("input", 100)
                                            put("output", 50)
                                            put("totalTokens", 150)
                                            // Intentionally omit cost -> must remain null, never 0.0
                                        })
                                    })
                                })
                            })
                        }
                        "cycle_model" -> {
                            sendSuccessResponse(req, buildJsonObject {
                                put("changed", true)
                                put("model", buildJsonObject {
                                    put("provider", "anthropic")
                                    put("id", "claude-sonnet-4-20250514")
                                })
                            })
                        }
                        "trigger_shortcut" -> sendSuccessResponse(req)
                        "update_editor_state" -> sendSuccessResponse(req)
                        "get_diagnostics" -> sendSuccessResponse(req, buildJsonObject {
                            put("protocolVersion", 1)
                            put("piVersion", "0.73.1")
                            put("nodeVersion", "v24.22.1")
                            put("pid", 99)
                            put("isStreaming", false)
                            put("loadedExtensions", buildJsonArray {})
                            put("disabledExtensions", buildJsonArray {})
                            put("extensionErrors", buildJsonArray {})
                            put("extensionCompatibilityWarnings", buildJsonArray {})
                            put("skillDiagnostics", buildJsonArray {})
                            put("mcpDiagnostics", buildJsonArray {})
                            put("settingsErrors", buildJsonArray {})
                        })
                    }
                }
                activeHost = host
                activeHosts += host
                host.start()
            }
        )

        val coordinator = AgentCoordinator(
            context = context,
            projectDao = db.projectDao(),
            taskDao = db.agentTaskDao(),
            timelineDao = db.chatTimelineDao(),
            settingsRepository = settingsRepo,
            keystoreVault = FakeInMemoryKeyVault(context),
            agentRuntime = runtime,
            diffEngine = GitDiffEngine()
        )

        val editorUpdates = CopyOnWriteArrayList<EditorBridgeUpdate>()
        val editorJob = launch { coordinator.editorBridgeUpdates.collect { editorUpdates += it } }

        try {
            // Boot reconciliation marks stale RUNNING task STOPPED while retaining session file
            waitUntil { db.agentTaskDao().getById("stale-task-1")?.status == TaskStatus.STOPPED }
            assertEquals("/tmp/stale-task-1.jsonl", db.agentTaskDao().getById("stale-task-1")?.agentSessionFilePath)

            // Reopening idle stale task loads historical usage without fabricating cost
            coordinator.openIdleTaskSession("stale-task-1").getOrThrow()
            waitUntil { coordinator.taskUsageTotals.value["stale-task-1"] != null }
            val loadedUsage = coordinator.taskUsageTotals.value["stale-task-1"]!!
            assertEquals(150, loadedUsage.totalTokens)
            assertNull("Cost must stay null when omitted by provider", loadedUsage.totalCostUsd)

            // Shortcuts loaded from get_extension_commands + triggerShortcut succeeds
            assertEquals(1, coordinator.runtimeShortcuts.value.size)
            assertEquals("ctrl+k", coordinator.runtimeShortcuts.value.first().key)
            assertTrue(coordinator.triggerShortcut("ctrl+k").isSuccess)

            // syncEditorState reaches IPC host
            coordinator.syncEditorState("hello world", 5, 5)
            waitUntil {
                activeHost?.receivedObjects?.any { it["type"]?.jsonPrimitive?.contentOrNull == "update_editor_state" } == true
            }

            // Extension UI editor (prefill), pasteToEditor, setEditorText, setTheme
            runtime.ensureStarted().getOrThrow()
            // Send an editor request via socket
            activeHost!!.sendJson(buildJsonObject {
                put("type", "extension_ui_request")
                put("id", "ed-1")
                put("taskId", "stale-task-1")
                put("method", "editor")
                put("title", "Edit Commit Message")
                put("prefill", "Initial draft")
            })
            waitUntil { coordinator.activeExtensionPrompt.value?.requestId == "ed-1" }
            assertEquals("Initial draft", coordinator.activeExtensionPrompt.value?.prefill)
            coordinator.respondToExtensionPrompt("ed-1", value = "Updated draft", cancelled = false).getOrThrow()

            activeHost!!.sendJson(buildJsonObject {
                put("type", "extension_ui_request")
                put("id", "ed-paste")
                put("taskId", "stale-task-1")
                put("method", "pasteToEditor")
                put("text", "pasted ")
                put("nextText", "hello pasted world")
                put("selectionEnd", 12)
            })
            activeHost!!.sendJson(buildJsonObject {
                put("type", "extension_ui_request")
                put("id", "ed-theme")
                put("taskId", "stale-task-1")
                put("method", "setTheme")
                put("theme", "air-dark")
            })
            waitUntil { editorUpdates.any { it.method == "pasteToEditor" } }
            assertEquals("hello pasted world", editorUpdates.last().text)
            waitUntil { settingsRepo.settingsFlow.first().themeMode == ThemeMode.DARK }

            // Reported cost in MessageEnd accumulates accurately alongside non-reported cost turns
            activeHost!!.sendJson(buildJsonObject {
                put("type", "message_end")
                put("taskId", "stale-task-1")
                put("message", buildJsonObject {
                    put("role", "assistant")
                    put("content", "Turn with cost")
                    put("usage", buildJsonObject {
                        put("input", 200)
                        put("output", 100)
                        put("totalTokens", 300)
                        put("cost", buildJsonObject { put("total", 0.0125) })
                    })
                })
            })
            waitUntil { coordinator.lastTurnUsage.value["stale-task-1"]?.totalTokens == 300 }
            val combinedUsage = coordinator.taskUsageTotals.value["stale-task-1"]!!
            assertEquals(450, combinedUsage.totalTokens)
            assertEquals(0.0125, combinedUsage.totalCostUsd!!, 0.0001)

            // cycleModel updates settings & task entity
            val cycled = coordinator.cycleModel("stale-task-1").getOrThrow()
            assertEquals("anthropic" to "claude-sonnet-4-20250514", cycled)
            assertEquals("anthropic", settingsRepo.settingsFlow.first().selectedProviderId)
            assertEquals("claude-sonnet-4-20250514", db.agentTaskDao().getById("stale-task-1")?.modelId)

            // Diagnostics parsing via coordinator
            val parsedDiag = coordinator.loadDiagnostics().getOrThrow()
            assertEquals("0.73.1", parsedDiag.piVersion)
            assertEquals(1, launchCount.get())
        } finally {
            editorJob.cancel()
            db.close()
            workspaceDir.deleteRecursively()
        }
    }
}
