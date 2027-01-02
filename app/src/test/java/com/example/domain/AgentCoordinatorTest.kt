package com.example.domain

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AirCodeDatabase
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.local.TimelineRole
import com.example.data.security.ApprovalPolicy
import com.example.data.security.KeystoreVault
import com.example.data.security.ProviderCredential
import com.example.data.security.SettingsRepository
import com.example.runtime.AgentApprovalRequest
import com.example.runtime.AgentImageInput
import com.example.runtime.AgentModelInfo
import com.example.runtime.AgentRuntimeStatus
import com.example.runtime.AgentStreamEvent
import com.example.workspace.GitDiffEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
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
import java.io.File

private class InMemoryVault(
    context: Context,
    private val map: MutableMap<String, ProviderCredential> = mutableMapOf(
        "openai" to ProviderCredential("openai", apiKey = "test-key")
    )
) : KeystoreVault(context) {
    override suspend fun getAllCredentials(): Map<String, ProviderCredential> = map.toMap()
    override suspend fun saveCredential(credential: ProviderCredential) {
        map[credential.providerId] = credential
    }
    override suspend fun clearAll() {
        map.clear()
    }
}

private class FakeCoordinatorRuntime : AgentRuntime {
    override val status = MutableStateFlow(AgentRuntimeStatus.READY)
    override val statusMessage = MutableStateFlow("Ready")
    override val nodeVersion = MutableStateFlow<String?>("v24.22.1")
    override val availableModels = MutableStateFlow<List<AgentModelInfo>>(emptyList())
    val eventBus = MutableSharedFlow<AgentStreamEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<AgentStreamEvent> = eventBus
    override val pendingApproval = MutableStateFlow<AgentApprovalRequest?>(null)

    var nextSessionId = "sess-1"
    var nextSessionFile: String? = null
    val sentPrompts = mutableListOf<Triple<String, String, List<AgentImageInput>>>()
    val steered = mutableListOf<Pair<String, String>>()
    val followedUp = mutableListOf<Pair<String, String>>()
    val extensionUiResponses = mutableListOf<Pair<String, JsonObject>>()
    var renamedTo: String? = null
    var thinkingLevel = "off"
    var reloadCalls = 0
    var compactCalls = 0
    var treeResponse: JsonObject = buildJsonObject {
        put("leafId", "e2")
        put("tree", buildJsonArray {
            add(buildJsonObject {
                put("entry", buildJsonObject {
                    put("id", "e1")
                    put("type", "message")
                    put("timestamp", "2026-01-01T00:00:00Z")
                })
                put("children", buildJsonArray {
                    add(buildJsonObject {
                        put("entry", buildJsonObject {
                            put("id", "e2")
                            put("type", "message")
                            put("timestamp", "2026-01-01T00:00:01Z")
                        })
                        put("children", buildJsonArray { })
                    })
                })
            })
        })
    }

    override suspend fun ensureStarted() = Result.success(Unit)
    override suspend fun syncCredentials(credentials: Map<String, ProviderCredential>) = Unit
    override suspend fun syncSingleCredential(credential: ProviderCredential) = Unit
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
    ): Result<Pair<String?, String?>> {
        eventBus.emit(AgentStreamEvent.SessionOpened(taskId, nextSessionId, nextSessionFile))
        return Result.success(nextSessionId to nextSessionFile)
    }

    override suspend fun sendPrompt(
        taskId: String,
        message: String,
        streamingBehavior: String?,
        images: List<AgentImageInput>
    ): Result<Unit> {
        sentPrompts += Triple(taskId, message, images)
        return Result.success(Unit)
    }

    override suspend fun steer(taskId: String, message: String, images: List<AgentImageInput>): Result<Unit> {
        steered += taskId to message
        return Result.success(Unit)
    }

    override suspend fun followUp(taskId: String, message: String, images: List<AgentImageInput>): Result<Unit> {
        followedUp += taskId to message
        return Result.success(Unit)
    }

    override suspend fun setModel(provider: String, modelId: String) = Result.success(Unit)
    override suspend fun abortRun() = Result.success(Unit)
    override suspend fun respondToApproval(requestId: String, approved: Boolean) = Unit

    override suspend fun respondToExtensionUi(requestId: String, response: JsonObject): Result<Unit> {
        extensionUiResponses += requestId to response
        return Result.success(Unit)
    }

    override suspend fun setSessionName(name: String): Result<Unit> {
        renamedTo = name
        return Result.success(Unit)
    }

    override suspend fun getThinkingLevels() = Result.success(buildJsonObject {
        put("thinkingLevel", thinkingLevel)
        put("availableThinkingLevels", buildJsonArray {
            add(JsonPrimitive("off"))
            add(JsonPrimitive("medium"))
            add(JsonPrimitive("high"))
        })
        put("supportsThinking", true)
    })

    override suspend fun setThinkingLevel(level: String): Result<JsonObject> {
        thinkingLevel = level
        return getThinkingLevels()
    }

    override suspend fun cycleThinkingLevel(): Result<JsonObject> {
        thinkingLevel = if (thinkingLevel == "off") "medium" else "high"
        return getThinkingLevels()
    }

    override suspend fun getExtensionCommands() = Result.success(buildJsonObject {
        put("commands", buildJsonArray {
            add(buildJsonObject {
                put("invocationName", "demo")
                put("description", "Demo extension command")
            })
        })
        put("skills", buildJsonArray {
            add(buildJsonObject {
                put("name", "skill:guide")
                put("description", "Guide skill")
            })
        })
    })

    override suspend fun compact(customInstructions: String?): Result<JsonObject> {
        compactCalls++
        return Result.success(buildJsonObject { put("tokensBefore", 1234) })
    }

    override suspend fun getSessionTree() = Result.success(treeResponse)

    override suspend fun navigateSessionTree(
        targetId: String,
        summarize: Boolean,
        customInstructions: String?,
        replaceInstructions: Boolean,
        label: String?
    ) = Result.success(buildJsonObject { put("cancelled", false) })

    override suspend fun forkSession(taskId: String, leafId: String): Result<Pair<String?, String?>> =
        Result.success("sess-forked" to null)

    override suspend fun exportSession() = Result.success("""{"type":"session","id":"sess-1"}""")
    override suspend fun importSession(taskId: String, content: String) = Result.success("sess-imported" to null)
    override suspend fun reloadAgentResources(): Result<Unit> {
        reloadCalls++
        return Result.success(Unit)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AgentCoordinatorTest {

    private lateinit var context: Context
    private lateinit var db: AirCodeDatabase
    private lateinit var runtime: FakeCoordinatorRuntime
    private lateinit var coordinator: AgentCoordinator
    private lateinit var workspaceDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AirCodeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runtime = FakeCoordinatorRuntime()
        workspaceDir = File(context.cacheDir, "coord-test-${System.nanoTime()}").apply { mkdirs() }
        coordinator = AgentCoordinator(
            context = context,
            projectDao = db.projectDao(),
            taskDao = db.agentTaskDao(),
            timelineDao = db.chatTimelineDao(),
            settingsRepository = SettingsRepository(context),
            keystoreVault = InMemoryVault(context),
            agentRuntime = runtime,
            diffEngine = GitDiffEngine()
        )
    }

    @After
    fun tearDown() {
        db.close()
        workspaceDir.deleteRecursively()
    }

    private suspend fun waitUntil(predicate: suspend () -> Boolean) {
        repeat(60) {
            if (predicate()) return
            delay(25)
        }
        assertTrue("Condition timed out", predicate())
    }

    @Test
    fun promptCompletedExtensionUiSteerFollowUpAndTreeLifecycleWorkTogether() = runBlocking {
        val project = ProjectEntity(id = "p1", name = "Demo", rootPath = workspaceDir.absolutePath)
        db.projectDao().upsert(project)

        val sessionsDir = File(context.filesDir, "pi-agent/sessions").apply { mkdirs() }
        val ownedSessionFile = File(sessionsDir, "task1.jsonl").apply { writeText("{\"type\":\"session\"}\n") }
        runtime.nextSessionFile = ownedSessionFile.absolutePath

        val taskId = coordinator.startNewTask(
            project = project,
            promptText = "/demo hello",
            providerId = "openai",
            modelId = "gpt-4.1",
            images = listOf(AgentImageInput("AAAA", "image/png"))
        ).getOrThrow()

        waitUntil { runtime.sentPrompts.size == 1 }
        assertEquals(1, runtime.sentPrompts[0].third.size)
        assertTrue(coordinator.runtimeCommands.value.any { it.name == "/demo" })

        // Extension UI status, widget, title, toolsExpanded, and select prompt
        runtime.eventBus.emit(
            AgentStreamEvent.ExtensionUiRequest(
                taskId = taskId,
                requestId = "ui-1",
                method = "setStatus",
                payload = buildJsonObject {
                    put("statusKey", "lint")
                    put("statusText", "Running checks")
                }
            )
        )
        runtime.eventBus.emit(
            AgentStreamEvent.ExtensionUiRequest(
                taskId = taskId,
                requestId = "ui-2",
                method = "setTitle",
                payload = buildJsonObject { put("title", "Custom Task Title") }
            )
        )
        runtime.eventBus.emit(
            AgentStreamEvent.ExtensionUiRequest(
                taskId = taskId,
                requestId = "ui-sel",
                method = "select",
                payload = buildJsonObject {
                    put("title", "Choose mode")
                    put("options", buildJsonArray { add(JsonPrimitive("Fast")); add(JsonPrimitive("Deep")) })
                }
            )
        )
        waitUntil { coordinator.activeExtensionPrompt.value?.requestId == "ui-sel" }
        assertEquals("Running checks", coordinator.extensionUiState.value.statuses["lint"])
        assertEquals("Custom Task Title", coordinator.extensionUiState.value.customTitle)

        coordinator.respondToExtensionPrompt("ui-sel", value = "Deep", cancelled = false).getOrThrow()
        assertNull(coordinator.activeExtensionPrompt.value)
        assertEquals("ui-sel", runtime.extensionUiResponses.last().first)

        // Running steer vs followUp routing
        coordinator.sendMessageInTask(taskId, "Steer immediately").getOrThrow()
        coordinator.queueFollowUpInTask(taskId, "Follow up later").getOrThrow()
        waitUntil { runtime.steered.size == 1 && runtime.followedUp.size == 1 }
        assertEquals("Steer immediately", runtime.steered[0].second)
        assertEquals("Follow up later", runtime.followedUp[0].second)

        // PromptCompleted while isStreaming=true keeps RUNNING; when isStreaming=false completes task cleanly
        runtime.eventBus.emit(AgentStreamEvent.PromptCompleted(taskId, isStreaming = true))
        delay(50)
        assertEquals(TaskStatus.RUNNING, db.agentTaskDao().getById(taskId)?.status)

        runtime.eventBus.emit(AgentStreamEvent.PromptCompleted(taskId, isStreaming = false))
        waitUntil { db.agentTaskDao().getById(taskId)?.status == TaskStatus.COMPLETED }

        // Rename, thinking level, compact, tree, fork, export, reload
        coordinator.renameTask(taskId, "Renamed Pi Task")
        assertEquals("Renamed Pi Task", runtime.renamedTo)

        val thinking = coordinator.setThinkingLevel(taskId, "high").getOrThrow()
        assertEquals("high", thinking.currentLevel)

        val compactMsg = coordinator.compactSession(taskId).getOrThrow()
        assertTrue(compactMsg.contains("1234"))

        val tree = coordinator.loadSessionTree(taskId).getOrThrow()
        assertEquals(2, tree.size)
        assertTrue(tree.last().isLeaf)

        coordinator.navigateSessionTree(taskId, "e1").getOrThrow()
        val forkedId = coordinator.forkSession(taskId, "e2").getOrThrow()
        assertNotNull(db.agentTaskDao().getById(forkedId))

        assertTrue(coordinator.exportSession(taskId).getOrThrow().contains("sess-1"))
        coordinator.reloadAgentResources().getOrThrow()
        assertEquals(1, runtime.reloadCalls)

        // Delete deletes task AND owned session file only
        coordinator.deleteTask(taskId).getOrThrow()
        assertNull(db.agentTaskDao().getById(taskId))
        assertFalse("Owned session file should be deleted", ownedSessionFile.exists())
        val timelineAfterDelete = db.chatTimelineDao().observeTimeline(taskId).first()
        assertTrue(timelineAfterDelete.none { it.role == TimelineRole.USER })
    }

    @Test
    fun deleteTaskRefusesToDeleteFileOutsidePiSessionsDirectory() = runBlocking {
        val project = ProjectEntity(id = "p2", name = "Boundary", rootPath = workspaceDir.absolutePath)
        db.projectDao().upsert(project)
        val outsideFile = File(workspaceDir, "important.txt").apply { writeText("keep me") }

        val taskId = "task-outside"
        db.agentTaskDao().upsert(
            com.example.data.local.AgentTaskEntity(
                id = taskId,
                projectId = project.id,
                agentSessionFilePath = outsideFile.absolutePath,
                title = "Boundary task",
                status = TaskStatus.COMPLETED,
                providerId = "openai",
                modelId = "gpt-4.1"
            )
        )

        coordinator.deleteTask(taskId).getOrThrow()
        assertNull(db.agentTaskDao().getById(taskId))
        assertTrue("Files outside pi-agent/sessions must NEVER be deleted", outsideFile.exists())
    }

    @Test
    fun nonFatalExtensionErrorShowsWarningWithoutFailingActiveRun() = runBlocking {
        val project = ProjectEntity(id = "p-ext-err", name = "ExtErr", rootPath = workspaceDir.absolutePath)
        db.projectDao().upsert(project)

        val notifications = mutableListOf<String>()
        val collectJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch {
            coordinator.extensionNotifications.collect { notifications += it }
        }

        try {
            val taskId = coordinator.startNewTask(
                project = project,
                promptText = "Keep running on extension warning",
                providerId = "openai",
                modelId = "gpt-4.1"
            ).getOrThrow()
            waitUntil { runtime.sentPrompts.size == 1 }

            // Non-fatal extension_error: emits warning notification + system entry, keeps RUNNING and active run intact
            runtime.eventBus.emit(
                AgentStreamEvent.ExtensionError(
                    taskId = taskId,
                    error = "Hook threw a benign warning",
                    extensionPath = "/tmp/extensions/sample-ext.mjs",
                    eventName = "tool_call"
                )
            )
            waitUntil {
                notifications.any { it.contains("Hook threw a benign warning") } &&
                    db.chatTimelineDao().observeTimeline(taskId).first().any {
                        it.role == TimelineRole.SYSTEM && it.content.contains("Hook threw a benign warning")
                    }
            }
            assertEquals(TaskStatus.RUNNING, db.agentTaskDao().getById(taskId)?.status)

            // Active run can still steer and receive subsequent deltas and complete normally
            coordinator.sendMessageInTask(taskId, "Still alive").getOrThrow()
            waitUntil { runtime.steered.size == 1 }

            runtime.eventBus.emit(AgentStreamEvent.TextDelta(taskId, "Recovered text"))
            runtime.eventBus.emit(AgentStreamEvent.MessageEnd(taskId, "assistant", "Recovered text", null))
            runtime.eventBus.emit(AgentStreamEvent.AgentEnd(taskId))
            waitUntil { db.agentTaskDao().getById(taskId)?.status == TaskStatus.COMPLETED }

            // Real runtime error on a second run DOES fail and drop the active run
            val task2Id = coordinator.startNewTask(
                project = project,
                promptText = "Fail on real runtime error",
                providerId = "openai",
                modelId = "gpt-4.1"
            ).getOrThrow()
            waitUntil { runtime.sentPrompts.size == 2 }

            runtime.eventBus.emit(AgentStreamEvent.RuntimeError(task2Id, "Fatal IPC crash"))
            waitUntil { db.agentTaskDao().getById(task2Id)?.status == TaskStatus.FAILED }
            val timeline2 = db.chatTimelineDao().observeTimeline(task2Id).first()
            assertTrue(timeline2.any { it.role == TimelineRole.ERROR && it.content.contains("Fatal IPC crash") })
        } finally {
            collectJob.cancel()
        }
    }
}
