package com.example.runtime

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

        val state = runtime.getSessionState().getOrThrow()
        assertEquals(sessionId, state["sessionId"]?.jsonPrimitive?.content)
        assertFalse(state["isStreaming"]?.jsonPrimitive?.content == "true")
        assertTrue(runtime.getSessionMessages().getOrThrow().isEmpty())
    }
}
