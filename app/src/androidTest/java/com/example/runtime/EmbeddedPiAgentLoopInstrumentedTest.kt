package com.example.runtime

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.security.ProviderCredential
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EmbeddedPiAgentLoopInstrumentedTest {
    @Test
    fun agentCompletesToolRoundTripAndStreamsFinalTextThroughKotlinBridge() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val runtime = EmbeddedAgentRuntime(context)
        runtime.ensureStarted().getOrThrow()

        val workspace = File(context.cacheDir, "pi-loop-smoke-${UUID.randomUUID()}")
        assertTrue(workspace.mkdirs() || workspace.isDirectory)
        File(workspace, "probe.txt").writeText("hello from Pi tool", Charsets.UTF_8)

        val mock = startMockOpenAiProvider()
        try {
            val openedSession = runtime.openSession(
                taskId = "pi-loop-smoke",
                cwd = workspace.absolutePath,
                sessionFile = null,
                newSession = true,
                provider = null,
                modelId = null
            ).getOrThrow()
            val originalSessionId = openedSession.first
            val originalSessionFile = requireNotNull(openedSession.second) {
                "Pi did not create a persistent session file"
            }

            runtime.syncSingleCredential(
                ProviderCredential(
                    providerId = "openai-compatible",
                    apiKey = "aircode-test-key",
                    baseUrl = "http://127.0.0.1:${mock.server.localPort}/v1",
                    customModelId = "aircode-mock-model"
                )
            )
            assertTrue(
                "Custom test model was not registered",
                runtime.availableModels.value.any {
                    it.provider == "openai-compatible" && it.id == "aircode-mock-model"
                }
            )
            runtime.setModel("openai-compatible", "aircode-mock-model").getOrThrow()

            val events = CopyOnWriteArrayList<AgentStreamEvent>()
            val completed = CompletableDeferred<Unit>()
            val collector = CoroutineScope(Dispatchers.IO).launch {
                runtime.events.collect { event ->
                    events += event
                    if (event is AgentStreamEvent.AgentEnd && event.taskId == "pi-loop-smoke") {
                        completed.complete(Unit)
                    }
                }
            }

            try {
                runtime.sendPrompt(
                    taskId = "pi-loop-smoke",
                    message = "Read probe.txt, then search it for the word hello, and report the exact matching line."
                ).getOrThrow()
                withTimeout(60_000) { completed.await() }
            } finally {
                collector.cancelAndJoin()
            }

            mock.worker.join(10_000)
            assertFalse("Mock provider did not finish both requests", mock.worker.isAlive)
            mock.failure.get()?.let { throw AssertionError("Mock provider failed", it) }

            val toolStarts = events.filterIsInstance<AgentStreamEvent.ToolExecutionStart>()
            val readStart = toolStarts.single { it.toolName == "read" }
            val grepStart = toolStarts.single { it.toolName == "grep" }
            val toolEnds = events.filterIsInstance<AgentStreamEvent.ToolExecutionEnd>()
            val readEnd = toolEnds.single { it.toolCallId == readStart.toolCallId }
            val grepEnd = toolEnds.single { it.toolCallId == grepStart.toolCallId }
            assertFalse("Pi read tool returned an error", readEnd.isError)
            assertTrue(readEnd.output.contains("hello from Pi tool"))
            assertFalse("Pi grep tool returned an error", grepEnd.isError)
            assertTrue(grepEnd.output.contains("hello from Pi tool"))

            val finalAssistant = events.filterIsInstance<AgentStreamEvent.MessageEnd>()
                .last { it.role == "assistant" }
            val streamedText = events.filterIsInstance<AgentStreamEvent.TextDelta>()
                .joinToString("") { it.delta }
            assertTrue(finalAssistant.fullText.contains("hello from Pi tool"))
            assertEquals(finalAssistant.fullText, streamedText)
            assertTrue(events.any { it is AgentStreamEvent.AgentEnd && it.taskId == "pi-loop-smoke" })

            val persistedMessages = runtime.getSessionMessages().getOrThrow()
            assertTrue("Tool result was not persisted", persistedMessages.toString().contains("hello from Pi tool"))

            val reopenedSession = runtime.openSession(
                taskId = "pi-loop-restore",
                cwd = workspace.absolutePath,
                sessionFile = originalSessionFile,
                newSession = false,
                provider = "openai-compatible",
                modelId = "aircode-mock-model"
            ).getOrThrow()
            assertEquals("Reopening changed the Pi session identity", originalSessionId, reopenedSession.first)
            val restoredMessages = runtime.getSessionMessages().getOrThrow()
            assertTrue(
                "Reopened Pi session did not restore its tool result",
                restoredMessages.toString().contains("hello from Pi tool")
            )
        } finally {
            mock.server.close()
            mock.worker.join(2_000)
        }
    }
}

private data class MockProvider(
    val server: ServerSocket,
    val worker: Thread,
    val failure: AtomicReference<Throwable?>
)

private fun startMockOpenAiProvider(): MockProvider {
    val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
    val failure = AtomicReference<Throwable?>(null)
    val responses = listOf(
        """
        data: {"id":"chatcmpl-aircode-1","object":"chat.completion.chunk","created":1,"model":"aircode-mock-model","choices":[{"index":0,"delta":{"role":"assistant","tool_calls":[{"index":0,"id":"call_read_probe","type":"function","function":{"name":"read","arguments":"{\"path\":\"probe.txt\"}"}}]},"finish_reason":null}]}

        data: {"id":"chatcmpl-aircode-1","object":"chat.completion.chunk","created":1,"model":"aircode-mock-model","choices":[{"index":0,"delta":{},"finish_reason":"tool_calls"}]}

        data: [DONE]

        """.trimIndent(),
        """
        data: {"id":"chatcmpl-aircode-2","object":"chat.completion.chunk","created":2,"model":"aircode-mock-model","choices":[{"index":0,"delta":{"role":"assistant","tool_calls":[{"index":0,"id":"call_grep_probe","type":"function","function":{"name":"grep","arguments":"{\"pattern\":\"hello\",\"path\":\"probe.txt\",\"literal\":true}"}}]},"finish_reason":null}]}

        data: {"id":"chatcmpl-aircode-2","object":"chat.completion.chunk","created":2,"model":"aircode-mock-model","choices":[{"index":0,"delta":{},"finish_reason":"tool_calls"}]}

        data: [DONE]

        """.trimIndent(),
        """
        data: {"id":"chatcmpl-aircode-3","object":"chat.completion.chunk","created":3,"model":"aircode-mock-model","choices":[{"index":0,"delta":{"role":"assistant","content":"Verified matching line: hello from Pi tool"},"finish_reason":null}]}

        data: {"id":"chatcmpl-aircode-3","object":"chat.completion.chunk","created":3,"model":"aircode-mock-model","choices":[{"index":0,"delta":{},"finish_reason":"stop"}]}

        data: [DONE]

        """.trimIndent()
    )
    val worker = Thread {
        try {
            responses.forEach { response ->
                server.accept().use { socket ->
                    socket.soTimeout = 15_000
                    consumeHttpRequest(socket.getInputStream())
                    val body = response.toByteArray(StandardCharsets.UTF_8)
                    val headers = (
                        "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: text/event-stream\r\n" +
                            "Cache-Control: no-cache\r\n" +
                            "Connection: close\r\n" +
                            "Content-Length: ${body.size}\r\n\r\n"
                        ).toByteArray(StandardCharsets.US_ASCII)
                    socket.getOutputStream().apply {
                        write(headers)
                        write(body)
                        flush()
                    }
                }
            }
        } catch (error: Throwable) {
            failure.set(error)
        } finally {
            runCatching { server.close() }
        }
    }.apply {
        name = "AirCodeMockOpenAIProvider"
        isDaemon = true
        start()
    }
    return MockProvider(server, worker, failure)
}

private fun consumeHttpRequest(input: InputStream) {
    val headers = mutableListOf<String>()
    while (true) {
        val line = readAsciiLine(input) ?: error("Unexpected EOF while reading HTTP headers")
        if (line.isEmpty()) break
        headers += line
    }
    val contentLength = headers.firstNotNullOfOrNull { header ->
        if (header.startsWith("Content-Length:", ignoreCase = true)) {
            header.substringAfter(":").trim().toIntOrNull()
        } else null
    }
    val chunked = headers.any { it.startsWith("Transfer-Encoding:", ignoreCase = true) && it.contains("chunked", true) }
    when {
        contentLength != null -> repeat(contentLength) {
            if (input.read() < 0) error("Unexpected EOF in HTTP request body")
        }
        chunked -> {
            while (true) {
                val sizeLine = readAsciiLine(input) ?: error("Unexpected EOF in chunked request")
                val size = sizeLine.substringBefore(";").trim().toInt(16)
                if (size == 0) {
                    readAsciiLine(input)
                    break
                }
                repeat(size) {
                    if (input.read() < 0) error("Unexpected EOF in HTTP request chunk")
                }
                readAsciiLine(input)
            }
        }
    }
}

private fun readAsciiLine(input: InputStream): String? {
    val bytes = ByteArrayOutputStream()
    while (true) {
        val value = input.read()
        if (value < 0) return if (bytes.size() == 0) null else bytes.toString("US-ASCII")
        if (value == 10) return bytes.toString("US-ASCII").trimEnd('\r')
        bytes.write(value)
    }
}
