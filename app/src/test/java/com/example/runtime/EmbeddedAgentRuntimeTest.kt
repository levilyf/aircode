package com.example.runtime

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AirCodeDatabase
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.local.TimelineRole
import com.example.data.security.KeystoreVault
import com.example.data.security.ProviderCredential
import com.example.data.security.SettingsRepository
import com.example.domain.AgentCoordinator
import com.example.workspace.GitDiffEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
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

private class TestInMemoryVault(
    context: Context
) : KeystoreVault(context) {
    private val creds = mutableMapOf(
        "openai" to ProviderCredential("openai", apiKey = "sk-test-recovery")
    )

    override suspend fun getAllCredentials(): Map<String, ProviderCredential> = creds.toMap()
    override suspend fun saveCredential(credential: ProviderCredential) {
        creds[credential.providerId] = credential
    }
    override suspend fun clearAll() {
        creds.clear()
    }
}

private class MockIpcHost(
    val generation: Int,
    private val ipcInfoFile: File,
    private val expectedToken: String,
    private val onExit: (Int) -> Unit,
    private val onCommand: MockIpcHost.(JsonObject) -> Unit
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
    @Volatile
    private var clientSocket: Socket? = null
    @Volatile
    private var writer: BufferedWriter? = null
    @Volatile
    private var stopped = false
    val receivedCommands = CopyOnWriteArrayList<String>()
    private val connectedLatch = CountDownLatch(1)

    val port: Int get() = serverSocket.localPort

    fun start() {
        ipcInfoFile.writeText(
            buildJsonObject {
                put("port", port)
                put("token", expectedToken)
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
                        val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: continue
                        receivedCommands += type
                        onCommand(obj)
                    }
                } catch (_: Throwable) {
                    // Closed during kill or shutdown
                }
            },
            "mock-ipc-host-$generation"
        ).apply {
            isDaemon = true
            start()
        }
    }

    fun awaitConnected(timeoutMs: Long = 3_000L): Boolean =
        connectedLatch.await(timeoutMs, TimeUnit.MILLISECONDS)

    @Synchronized
    fun sendJson(obj: JsonObject) {
        val w = writer ?: return
        runCatching {
            w.write(obj.toString())
            w.newLine()
            w.flush()
        }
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

    fun simulateCrash(exitCode: Int = 137) {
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EmbeddedAgentRuntimeTest {

    private lateinit var context: Context
    private val activeHosts = CopyOnWriteArrayList<MockIpcHost>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, "pi-ipc.json").delete()
        File(context.filesDir, "pi-agent").deleteRecursively()
        File(context.filesDir, "workspaces").deleteRecursively()
    }

    @After
    fun tearDown() {
        activeHosts.forEach { it.closeQuietly() }
        activeHosts.clear()
        File(context.filesDir, "pi-ipc.json").delete()
    }

    private suspend fun waitUntil(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(20)
        }
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
    }

    private fun handleDefaultControlCommand(host: MockIpcHost, req: JsonObject): Boolean {
        val cmd = req["type"]?.jsonPrimitive?.contentOrNull ?: return false
        return when (cmd) {
            "auth" -> {
                host.sendSuccessResponse(
                    req,
                    buildJsonObject { put("nodeVersion", "v24.22.1") }
                )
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
                host.sendSuccessResponse(
                    req,
                    buildJsonObject {
                        put("thinkingLevel", "off")
                        put("availableThinkingLevels", buildJsonArray {})
                        put("supportsThinking", false)
                    }
                )
                true
            }
            "get_extension_commands" -> {
                host.sendSuccessResponse(req, buildJsonObject { put("commands", buildJsonArray {}) })
                true
            }
            else -> false
        }
    }

    @Test
    fun losslessSocketStreamBatchesRapidTextDeltasWithoutDrops(): Unit = runBlocking {
        var hostRef: MockIpcHost? = null
        val runtime = EmbeddedAgentRuntime(
            context = context,
            defaultCommandTimeoutMs = 2_000L,
            longCommandTimeoutMs = 5_000L,
            batchWindowMs = 25L,
            customHostLauncher = AgentHostLauncher { ipcInfoFile, _, _, token, onExit ->
                val host = MockIpcHost(1, ipcInfoFile, token, onExit) { req ->
                    if (handleDefaultControlCommand(this, req)) return@MockIpcHost
                    when (req["type"]?.jsonPrimitive?.contentOrNull) {
                        "open_session" -> sendSuccessResponse(
                            req,
                            buildJsonObject { put("sessionId", "s-lossless") }
                        )
                    }
                }
                hostRef = host
                activeHosts += host
                host.start()
            }
        )

        val collected = CopyOnWriteArrayList<AgentStreamEvent>()
        val collectJob = launch {
            runtime.events.collect { event ->
                collected += event
            }
        }
        delay(20)

        try {
            runtime.ensureStarted().getOrThrow()
            runtime.openSession(
                taskId = "task-lossless",
                cwd = context.filesDir.absolutePath,
                sessionFile = null,
                newSession = true,
                provider = "openai",
                modelId = "gpt-4.1"
            ).getOrThrow()

            val host = hostRef!!
            assertTrue(host.awaitConnected())
            val totalChunks = 320
            val expectedText = StringBuilder()
            for (i in 0 until totalChunks) {
                val piece = "[$i]"
                expectedText.append(piece)
                host.sendJson(
                    buildJsonObject {
                        put("type", "message_update")
                        put("taskId", "task-lossless")
                        put("assistantMessageEvent", buildJsonObject {
                            put("type", "text_delta")
                            put("delta", piece)
                        })
                    }
                )
            }
            host.sendJson(
                buildJsonObject {
                    put("type", "tool_execution_update")
                    put("taskId", "task-lossless")
                    put("toolCallId", "call-1")
                    put("toolName", "bash")
                    put("partialResult", buildJsonObject { put("content", "barrier") })
                }
            )
            host.sendJson(
                buildJsonObject {
                    put("type", "message_end")
                    put("taskId", "task-lossless")
                    put("message", buildJsonObject {
                        put("role", "assistant")
                        put("content", expectedText.toString())
                    })
                }
            )

            waitUntil { collected.any { it is AgentStreamEvent.MessageEnd } }

            val textEvents = collected.filterIsInstance<AgentStreamEvent.TextDelta>()
            val combined = textEvents.joinToString("") { it.delta }
            assertEquals(expectedText.toString(), combined)
            assertTrue(
                "Expected 320 deltas to batch into fewer events (was ${textEvents.size})",
                textEvents.size < totalChunks
            )

            val lastDeltaIdx = collected.indexOfLast { it is AgentStreamEvent.TextDelta }
            val barrierIdx = collected.indexOfFirst { it is AgentStreamEvent.ToolExecutionUpdate }
            assertTrue("TextDelta must flush before ToolExecutionUpdate", lastDeltaIdx < barrierIdx)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun longCommandsUseExtendedTimeoutAndAbortOnCancelOrTimeout(): Unit = runBlocking {
        val scheduledReplies = CopyOnWriteArrayList<Thread>()
        var hostRef: MockIpcHost? = null
        val runtime = EmbeddedAgentRuntime(
            context = context,
            defaultCommandTimeoutMs = 220L,
            longCommandTimeoutMs = 1_400L,
            batchWindowMs = 10L,
            customHostLauncher = AgentHostLauncher { ipcInfoFile, _, _, token, onExit ->
                val host = MockIpcHost(1, ipcInfoFile, token, onExit) { req ->
                    if (handleDefaultControlCommand(this, req)) return@MockIpcHost
                    when (req["type"]?.jsonPrimitive?.contentOrNull) {
                        "set_session_name" -> {
                            // Delays 450ms -> exceeds short defaultCommandTimeoutMs (220ms)
                            scheduledReplies += Thread {
                                Thread.sleep(450L)
                                sendSuccessResponse(req)
                            }.apply { isDaemon = true; start() }
                        }
                        "compact" -> {
                            val custom = req["customInstructions"]?.jsonPrimitive?.contentOrNull
                            val delayMs = when (custom) {
                                "hang" -> 3_000L
                                else -> 450L // > default (220ms), < long (1400ms)
                            }
                            scheduledReplies += Thread {
                                Thread.sleep(delayMs)
                                sendSuccessResponse(req, buildJsonObject { put("tokensBefore", 500) })
                            }.apply { isDaemon = true; start() }
                        }
                        "export_session" -> {
                            scheduledReplies += Thread {
                                Thread.sleep(450L)
                                sendSuccessResponse(req, buildJsonObject { put("content", "exported-jsonl") })
                            }.apply { isDaemon = true; start() }
                        }
                        "navigate_tree" -> {
                            val summarize = req["summarize"]?.jsonPrimitive?.booleanOrNull == true
                            val delayMs = if (summarize) {
                                val custom = req["customInstructions"]?.jsonPrimitive?.contentOrNull
                                if (custom == "hang") 3_000L else 450L
                            } else {
                                450L
                            }
                            scheduledReplies += Thread {
                                Thread.sleep(delayMs)
                                sendSuccessResponse(req, buildJsonObject { put("cancelled", false) })
                            }.apply { isDaemon = true; start() }
                        }
                    }
                }
                hostRef = host
                activeHosts += host
                host.start()
            }
        )

        runtime.ensureStarted().getOrThrow()
        val host = hostRef!!

        // 1. Short command still respects short timeout (fails at 220ms when host takes 450ms)
        val shortResult = runtime.setSessionName("Too slow for short cmd")
        assertTrue(shortResult.isFailure)

        // 2. Long commands succeed past short timeout because they use longCommandTimeoutMs (1400ms)
        val compactOk = runtime.compact("fast-enough").getOrThrow()
        assertEquals("500", compactOk["tokensBefore"]?.jsonPrimitive?.contentOrNull)

        val exportOk = runtime.exportSession().getOrThrow()
        assertEquals("exported-jsonl", exportOk)

        val treeSummaryOk = runtime.navigateSessionTree("node-1", summarize = true).getOrThrow()
        assertEquals("false", treeSummaryOk["cancelled"]?.jsonPrimitive?.contentOrNull)

        // 3. Cancelling in-flight compact() propagates CancellationException and sends abort_compaction
        var compactCaughtCancel = false
        val cancelCompactJob = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                runtime.compact("hang")
            } catch (_: CancellationException) {
                compactCaughtCancel = true
            }
        }
        waitUntil { host.receivedCommands.count { it == "compact" } == 2 }
        cancelCompactJob.cancel()
        cancelCompactJob.join()
        assertTrue(compactCaughtCancel)
        waitUntil { "abort_compaction" in host.receivedCommands }

        // 4. Cancelling summarize navigateSessionTree sends abort_branch_summary
        var treeCaughtCancel = false
        val cancelTreeJob = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                runtime.navigateSessionTree("node-2", summarize = true, customInstructions = "hang")
            } catch (_: CancellationException) {
                treeCaughtCancel = true
            }
        }
        waitUntil { host.receivedCommands.count { it == "navigate_tree" } == 2 }
        cancelTreeJob.cancel()
        cancelTreeJob.join()
        assertTrue(treeCaughtCancel)
        waitUntil { "abort_branch_summary" in host.receivedCommands }

        // 5. Waiting past longCommandTimeoutMs on compact returns failure and still sends abort_compaction
        val countBeforeTimeout = host.receivedCommands.count { it == "abort_compaction" }
        val timedOutCompact = runtime.compact("hang")
        assertTrue(timedOutCompact.isFailure)
        waitUntil { host.receivedCommands.count { it == "abort_compaction" } > countBeforeTimeout }
    }

    @Test
    fun processDeathDuringActiveTaskRecoversAndCompletesOnRestartInSameSession(): Unit = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AirCodeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val workspaceDir = File(context.cacheDir, "recovery-ws-${System.nanoTime()}").apply { mkdirs() }
        val launchCount = AtomicInteger(0)
        val hostsByGen = ConcurrentHashMapCompat()

        val runtime = EmbeddedAgentRuntime(
            context = context,
            defaultCommandTimeoutMs = 2_000L,
            longCommandTimeoutMs = 5_000L,
            batchWindowMs = 10L,
            customHostLauncher = AgentHostLauncher { ipcInfoFile, agentDir, _, token, onExit ->
                val gen = launchCount.incrementAndGet()
                val sessionFile = File(agentDir, "sessions/recover-task.jsonl").apply {
                    parentFile?.mkdirs()
                    if (!exists()) writeText("{\"type\":\"session\",\"id\":\"sess-recover\"}\n")
                }
                val host = MockIpcHost(gen, ipcInfoFile, token, onExit) { req ->
                    if (handleDefaultControlCommand(this, req)) return@MockIpcHost
                    when (req["type"]?.jsonPrimitive?.contentOrNull) {
                        "open_session" -> {
                            sendSuccessResponse(
                                req,
                                buildJsonObject {
                                    put("sessionId", "sess-recover-g$gen")
                                    put("sessionFile", sessionFile.absolutePath)
                                }
                            )
                        }
                        "prompt" -> {
                            val tid = req["taskId"]?.jsonPrimitive?.contentOrNull ?: ""
                            sendSuccessResponse(req)
                            if (gen == 1) {
                                // Generation 1 starts streaming, then crashes mid-turn
                                sendJson(buildJsonObject {
                                    put("type", "agent_start")
                                    put("taskId", tid)
                                })
                                sendJson(buildJsonObject {
                                    put("type", "message_update")
                                    put("taskId", tid)
                                    put("assistantMessageEvent", buildJsonObject {
                                        put("type", "text_delta")
                                        put("delta", "Partial before crash")
                                    })
                                })
                            } else {
                                // Generation 2 completes cleanly
                                sendJson(buildJsonObject {
                                    put("type", "agent_start")
                                    put("taskId", tid)
                                })
                                sendJson(buildJsonObject {
                                    put("type", "message_update")
                                    put("taskId", tid)
                                    put("assistantMessageEvent", buildJsonObject {
                                        put("type", "text_delta")
                                        put("delta", "Recovered in gen 2")
                                    })
                                })
                                sendJson(buildJsonObject {
                                    put("type", "message_end")
                                    put("taskId", tid)
                                    put("message", buildJsonObject {
                                        put("role", "assistant")
                                        put("content", "Recovered in gen 2")
                                    })
                                })
                                sendJson(buildJsonObject {
                                    put("type", "agent_end")
                                    put("taskId", tid)
                                })
                            }
                        }
                    }
                }
                hostsByGen[gen] = host
                activeHosts += host
                host.start()
            }
        )

        val coordinator = AgentCoordinator(
            context = context,
            projectDao = db.projectDao(),
            taskDao = db.agentTaskDao(),
            timelineDao = db.chatTimelineDao(),
            settingsRepository = SettingsRepository(context),
            keystoreVault = TestInMemoryVault(context),
            agentRuntime = runtime,
            diffEngine = GitDiffEngine()
        )

        try {
            val project = ProjectEntity(
                id = "p-crash-recover",
                name = "Recovery",
                rootPath = workspaceDir.absolutePath
            )
            db.projectDao().upsert(project)

            val taskId = coordinator.startNewTask(
                project = project,
                promptText = "First turn before crash",
                providerId = "openai",
                modelId = "gpt-4.1"
            ).getOrThrow()

            waitUntil {
                hostsByGen[1]?.receivedCommands?.contains("prompt") == true &&
                    db.chatTimelineDao().observeTimeline(taskId).first().any {
                        it.role == TimelineRole.ASSISTANT && it.content.contains("Partial before crash")
                    }
            }
            assertEquals(AgentRuntimeStatus.READY, runtime.status.value)
            assertTrue(File(context.filesDir, "pi-ipc.json").exists())

            // Kill host generation 1 mid-turn
            hostsByGen[1]!!.simulateCrash(exitCode = 137)

            waitUntil {
                runtime.status.value == AgentRuntimeStatus.ERROR &&
                    db.agentTaskDao().getById(taskId)?.status == TaskStatus.FAILED
            }
            assertFalse("Crashed IPC file must be removed", File(context.filesDir, "pi-ipc.json").exists())
            assertNull(runtime.pendingApproval.value)
            val failedTimeline = db.chatTimelineDao().observeTimeline(taskId).first()
            assertTrue(
                "Expected crash error entry in timeline, got: $failedTimeline",
                failedTimeline.any {
                    it.role == TimelineRole.ERROR &&
                        it.isError &&
                        (it.content.contains("137") || it.content.contains("IPC connection closed"))
                }
            )

            // Resume same task inside the same coordinator + runtime instance -> spawns generation 2
            coordinator.sendMessageInTask(taskId, "Retry after process crash").getOrThrow()

            waitUntil {
                launchCount.get() == 2 &&
                    db.agentTaskDao().getById(taskId)?.status == TaskStatus.COMPLETED
            }
            assertEquals(AgentRuntimeStatus.READY, runtime.status.value)
            val host2 = hostsByGen[2]
            assertNotNull(host2)
            assertTrue("New host must receive synced credentials", "set_provider_auth" in host2!!.receivedCommands)
            assertTrue("New host must re-open session", "open_session" in host2.receivedCommands)
            assertTrue("New host must receive follow-up prompt", "prompt" in host2.receivedCommands)

            val recoveredTimeline = db.chatTimelineDao().observeTimeline(taskId).first()
            assertTrue(recoveredTimeline.any { it.role == TimelineRole.ASSISTANT && it.content == "Recovered in gen 2" })
            assertEquals("sess-recover-g2", db.agentTaskDao().getById(taskId)?.agentSessionId)
        } finally {
            db.close()
            workspaceDir.deleteRecursively()
        }
    }

    @Test
    fun staleIpcFileAndInFlightCommandRecoverCleanlyOnRestart(): Unit = runBlocking {
        // Pre-seed stale pi-ipc.json pointing to an unused port before first boot
        val unusedPort = ServerSocket(0).use { it.localPort }
        File(context.filesDir, "pi-ipc.json").writeText("""{"port":$unusedPort,"token":"dead-token"}""")

        val launchCount = AtomicInteger(0)
        var currentHost: MockIpcHost? = null
        val runtime = EmbeddedAgentRuntime(
            context = context,
            defaultCommandTimeoutMs = 2_000L,
            longCommandTimeoutMs = 5_000L,
            batchWindowMs = 10L,
            customHostLauncher = AgentHostLauncher { ipcInfoFile, _, _, token, onExit ->
                val gen = launchCount.incrementAndGet()
                val host = MockIpcHost(gen, ipcInfoFile, token, onExit) { req ->
                    if (handleDefaultControlCommand(this, req)) return@MockIpcHost
                    when (req["type"]?.jsonPrimitive?.contentOrNull) {
                        "open_session" -> sendSuccessResponse(req, buildJsonObject { put("sessionId", "s-$gen") })
                        "get_session_tree" -> {
                            if (gen == 1) {
                                // Intentionally never reply; host dies mid-command
                            } else {
                                sendSuccessResponse(req, buildJsonObject { put("tree", buildJsonArray {}) })
                            }
                        }
                    }
                }
                currentHost = host
                activeHosts += host
                host.start()
            }
        )

        // First boot discards stale pi-ipc.json and starts host generation 1
        runtime.ensureStarted().getOrThrow()
        assertEquals(1, launchCount.get())
        assertEquals(AgentRuntimeStatus.READY, runtime.status.value)

        // Trigger in-flight command and kill host generation 1 cleanly via exit callback first
        var treeResult: Result<JsonObject>? = null
        val inFlightJob = launch {
            treeResult = runtime.getSessionTree()
        }
        waitUntil { currentHost?.receivedCommands?.contains("get_session_tree") == true }
        currentHost!!.simulateCrash(exitCode = 143)
        inFlightJob.join()

        assertNotNull(treeResult)
        assertTrue("In-flight command must fail immediately on host crash", treeResult!!.isFailure)
        assertEquals(AgentRuntimeStatus.ERROR, runtime.status.value)

        // Second ensureStarted() on the same instance launches generation 2 and works cleanly
        runtime.ensureStarted().getOrThrow()
        assertEquals(2, launchCount.get())
        assertEquals(AgentRuntimeStatus.READY, runtime.status.value)
        assertTrue(runtime.getSessionTree().isSuccess)
    }
}

private class ConcurrentHashMapCompat : java.util.concurrent.ConcurrentHashMap<Int, MockIpcHost>()
