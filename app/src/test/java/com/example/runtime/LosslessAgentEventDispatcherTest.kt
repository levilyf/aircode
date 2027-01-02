package com.example.runtime

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LosslessAgentEventDispatcherTest {

    @Test
    fun deliversBurstOfEventsLosslesslyEvenWithSlowCollectorAndBatchesTextDeltas() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val dispatcher = LosslessAgentEventDispatcher(
            scope = scope,
            batchWindowMs = 25L,
            maxBatchedChars = 10_000
        )

        val received = mutableListOf<AgentStreamEvent>()
        val doneSignal = CompletableDeferred<Unit>()
        val collectJob = scope.launch {
            dispatcher.events.collect { event ->
                // Simulate a slow Room/UI collector (would overflow a bounded 128 buffer on tryEmit).
                delay(1)
                received += event
                if (event is AgentStreamEvent.AgentEnd) {
                    doneSignal.complete(Unit)
                }
            }
        }

        // Wait briefly so collector subscription is active.
        delay(20)

        val expectedText = StringBuilder()
        dispatcher.enqueue(AgentStreamEvent.AgentStart("t1"))
        // 500 rapid text deltas (> 128 capacity!)
        for (i in 0 until 500) {
            val chunk = "tok$i "
            expectedText.append(chunk)
            dispatcher.enqueue(AgentStreamEvent.TextDelta("t1", chunk))
        }
        // Barrier event flushes buffered text deltas BEFORE ToolExecutionStart
        dispatcher.enqueue(AgentStreamEvent.ToolExecutionStart("t1", "call-1", "read", "a.kt"))
        // 300 non-text events (> 128 capacity!) under slow collector backpressure
        for (i in 0 until 300) {
            dispatcher.enqueue(AgentStreamEvent.ToolExecutionUpdate("t1", "call-1", "read", "line-$i"))
        }
        dispatcher.enqueue(AgentStreamEvent.ToolExecutionEnd("t1", "call-1", "read", "done", false))
        dispatcher.enqueue(AgentStreamEvent.TextDelta("t1", "final-"))
        dispatcher.enqueue(AgentStreamEvent.TextDelta("t1", "tail"))
        dispatcher.enqueue(AgentStreamEvent.MessageEnd("t1", "assistant", "final-tail", null))
        dispatcher.enqueue(AgentStreamEvent.AgentEnd("t1"))

        doneSignal.await()

        val firstTextJoined = received
            .takeWhile { it !is AgentStreamEvent.ToolExecutionStart }
            .filterIsInstance<AgentStreamEvent.TextDelta>()
            .joinToString("") { it.delta }
        assertEquals(expectedText.toString(), firstTextJoined)

        val firstBatchCount = received
            .takeWhile { it !is AgentStreamEvent.ToolExecutionStart }
            .count { it is AgentStreamEvent.TextDelta }
        assertTrue("Expected 500 rapid TextDeltas to be batched into fewer events, got $firstBatchCount", firstBatchCount < 100)

        val updates = received.filterIsInstance<AgentStreamEvent.ToolExecutionUpdate>()
        assertEquals("No ToolExecutionUpdate events may be dropped", 300, updates.size)
        assertEquals("line-0", updates.first().partialOutput)
        assertEquals("line-299", updates.last().partialOutput)

        // Verify causal order: first text -> ToolExecutionStart -> updates -> ToolExecutionEnd -> final tail text -> MessageEnd -> AgentEnd
        val idxToolStart = received.indexOfFirst { it is AgentStreamEvent.ToolExecutionStart }
        val idxLastUpdate = received.indexOfLast { it is AgentStreamEvent.ToolExecutionUpdate }
        val idxToolEnd = received.indexOfFirst { it is AgentStreamEvent.ToolExecutionEnd }
        val idxTailText = received.indexOfLast { it is AgentStreamEvent.TextDelta }
        val idxMsgEnd = received.indexOfFirst { it is AgentStreamEvent.MessageEnd }
        val idxAgentEnd = received.indexOfFirst { it is AgentStreamEvent.AgentEnd }

        assertTrue(idxToolStart in 1 until idxLastUpdate)
        assertTrue(idxLastUpdate < idxToolEnd)
        assertTrue(idxToolEnd < idxTailText)
        assertTrue(idxTailText < idxMsgEnd)
        assertTrue(idxMsgEnd < idxAgentEnd)
        assertEquals("final-tail", (received[idxTailText] as AgentStreamEvent.TextDelta).delta)

        dispatcher.close()
        collectJob.cancel()
        scope.cancel()
    }
}
