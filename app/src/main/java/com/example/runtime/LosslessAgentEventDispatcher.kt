package com.example.runtime

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Lossless agent event queue that never drops events under backpressure and
 * coalesces consecutive [AgentStreamEvent.TextDelta] events per task within a
 * short batching window while preserving strict causal ordering against all
 * other event types.
 */
internal class LosslessAgentEventDispatcher(
    scope: CoroutineScope,
    private val batchWindowMs: Long = DEFAULT_BATCH_WINDOW_MS,
    private val maxBatchedChars: Int = DEFAULT_MAX_BATCHED_CHARS,
    private val nowMs: () -> Long = { System.currentTimeMillis() }
) {
    private val queue = Channel<AgentStreamEvent>(capacity = Channel.UNLIMITED)
    private val _events = MutableSharedFlow<AgentStreamEvent>(
        replay = 0,
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.SUSPEND
    )
    val events: SharedFlow<AgentStreamEvent> = _events.asSharedFlow()

    init {
        scope.launch {
            runLoop()
        }
    }

    fun enqueue(event: AgentStreamEvent) {
        val result = queue.trySend(event)
        check(result.isSuccess) { "Agent event queue rejected event: $result" }
    }

    private suspend fun runLoop() {
        var pendingText: AgentStreamEvent.TextDelta? = null
        var pendingDeadlineMs = 0L

        suspend fun flushPending() {
            val buffered = pendingText ?: return
            pendingText = null
            _events.emit(buffered)
        }

        while (true) {
            val currentPending = pendingText
            if (currentPending == null) {
                val next = queue.receiveCatching().getOrNull() ?: break
                if (next is AgentStreamEvent.TextDelta) {
                    if (batchWindowMs <= 0L || next.delta.length >= maxBatchedChars) {
                        _events.emit(next)
                    } else {
                        pendingText = next
                        pendingDeadlineMs = nowMs() + batchWindowMs
                    }
                } else {
                    _events.emit(next)
                }
                continue
            }

            val remaining = pendingDeadlineMs - nowMs()
            if (remaining <= 0L) {
                flushPending()
                continue
            }

            val timedNext = withTimeoutOrNull(remaining) {
                queue.receiveCatching()
            }
            if (timedNext == null) {
                // Batch window expired; emit accumulated TextDelta now.
                flushPending()
                continue
            }
            val next = timedNext.getOrNull()
            if (next == null) {
                // Channel closed; flush any pending text before exiting.
                flushPending()
                break
            }

            if (next is AgentStreamEvent.TextDelta && next.taskId == currentPending.taskId) {
                val merged = currentPending.copy(
                    delta = currentPending.delta + next.delta,
                    rawEvent = next.rawEvent ?: currentPending.rawEvent
                )
                if (merged.delta.length >= maxBatchedChars) {
                    pendingText = null
                    _events.emit(merged)
                } else {
                    pendingText = merged
                }
            } else {
                flushPending()
                if (next is AgentStreamEvent.TextDelta) {
                    if (batchWindowMs <= 0L || next.delta.length >= maxBatchedChars) {
                        _events.emit(next)
                    } else {
                        pendingText = next
                        pendingDeadlineMs = nowMs() + batchWindowMs
                    }
                } else {
                    _events.emit(next)
                }
            }
        }
    }

    fun close() {
        queue.close()
    }

    companion object {
        const val DEFAULT_BATCH_WINDOW_MS = 20L
        const val DEFAULT_MAX_BATCHED_CHARS = 4096
    }
}
