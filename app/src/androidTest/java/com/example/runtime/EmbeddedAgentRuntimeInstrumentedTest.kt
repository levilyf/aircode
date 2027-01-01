package com.example.runtime

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EmbeddedAgentRuntimeInstrumentedTest {
    @Test
    fun embeddedPiHostStartsAndOpensPersistentSession() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val runtime = EmbeddedAgentRuntime(context)

        val started = runtime.ensureStarted()
        assertTrue(
            started.exceptionOrNull()?.stackTraceToString() ?: "Embedded Pi runtime failed to start",
            started.isSuccess
        )
        assertEquals(AgentRuntimeStatus.READY, runtime.status.value)

        val workspace = File(context.cacheDir, "pi-runtime-smoke-${UUID.randomUUID()}")
        assertTrue(workspace.mkdirs() || workspace.isDirectory)

        val opened = runtime.openSession(
            taskId = "instrumented-runtime-smoke",
            cwd = workspace.absolutePath,
            sessionFile = null,
            newSession = true,
            provider = null,
            modelId = null
        )
        assertTrue(
            opened.exceptionOrNull()?.stackTraceToString() ?: "Pi failed to open a session",
            opened.isSuccess
        )

        val sessionId = opened.getOrThrow().first
        assertTrue("Pi did not return a session id", !sessionId.isNullOrBlank())

        runtime.setSessionName("Runtime smoke session").getOrThrow()
        runtime.setAutoCompactionEnabled(false).getOrThrow()
        runtime.setAutoRetryEnabled(false).getOrThrow()
        runtime.setQueueModes("all", "one-at-a-time").getOrThrow()
        runtime.setThinkingLevel("off").getOrThrow()

        val state = runtime.getSessionState().getOrThrow()
        assertEquals(sessionId, state["sessionId"]?.jsonPrimitive?.content)
        assertEquals("Runtime smoke session", state["sessionName"]?.jsonPrimitive?.content)
        assertFalse(state["isStreaming"]?.jsonPrimitive?.content == "true")
        assertFalse(state["autoCompactionEnabled"]?.jsonPrimitive?.content == "true")
        assertFalse(state["autoRetryEnabled"]?.jsonPrimitive?.content == "true")
        assertEquals("all", state["steeringMode"]?.jsonPrimitive?.content)
        assertEquals("one-at-a-time", state["followUpMode"]?.jsonPrimitive?.content)
        assertTrue(runtime.getSessionMessages().getOrThrow().isEmpty())

        val tools = runtime.getSessionTools().getOrThrow()
        val toolNames = tools["all"]?.jsonArray?.mapNotNull { item ->
            item.jsonObject["name"]?.jsonPrimitive?.content
        }.orEmpty()
        assertTrue("Pi read tool missing", "read" in toolNames)
        assertTrue("Pi bash tool missing", "bash" in toolNames)
        val activeTools = runtime.setActiveTools(listOf("read", "bash")).getOrThrow()
            .map { it.jsonPrimitive.content }
        assertEquals(listOf("read", "bash"), activeTools)
        runtime.getExtensionCommands().getOrThrow()

        val tree = runtime.getSessionTree().getOrThrow()
        assertEquals(sessionId, tree["sessionId"]?.jsonPrimitive?.content)
        val leafId = tree["leafId"]?.jsonPrimitive?.content
        assertTrue("Session tree leaf was not persisted", !leafId.isNullOrBlank())

        val exported = runtime.exportSession().getOrThrow()
        val imported = runtime.importSession("instrumented-runtime-import", exported).getOrThrow()
        assertNotEquals(sessionId, imported.first)

        val forked = runtime.forkSession("instrumented-runtime-fork", leafId!!).getOrThrow()
        assertNotEquals(imported.first, forked.first)
        val forkState = runtime.getSessionState().getOrThrow()
        assertEquals(forked.first, forkState["sessionId"]?.jsonPrimitive?.content)
        runtime.clearQueuedMessages().getOrThrow()

        // A second Kotlin runtime instance must reconnect to the existing Node
        // host rather than starting a competing embedded process.
        val reconnectedRuntime = EmbeddedAgentRuntime(context)
        val reconnected = reconnectedRuntime.ensureStarted()
        assertTrue(
            reconnected.exceptionOrNull()?.stackTraceToString() ?: "IPC reconnect failed",
            reconnected.isSuccess
        )
        val reopened = reconnectedRuntime.openSession(
            taskId = "instrumented-runtime-reopen",
            cwd = workspace.absolutePath,
            sessionFile = forked.second,
            newSession = false,
            provider = null,
            modelId = null
        )
        assertTrue(
            reopened.exceptionOrNull()?.stackTraceToString() ?: "Persisted Pi session failed to reopen",
            reopened.isSuccess
        )
        assertEquals(forked.first, reopened.getOrThrow().first)
        assertEquals(
            "Runtime smoke session",
            reconnectedRuntime.getSessionState().getOrThrow()["sessionName"]?.jsonPrimitive?.content
        )
    }
}
