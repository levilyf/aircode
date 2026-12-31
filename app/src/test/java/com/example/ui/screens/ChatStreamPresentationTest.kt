package com.example.ui.screens

import com.example.ui.components.elapsedSecondsText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatStreamPresentationTest {
    @Test
    fun waitingStatusUsesOnlyTheThreeStableLabels() {
        assertEquals("Starting…", waitingStatusLabel("Starting Air Code runtime..."))
        assertEquals("Starting…", waitingStatusLabel("Resuming agent session..."))
        assertEquals("Writing…", waitingStatusLabel("Running write: src/Main.kt"))
        assertEquals("Writing…", waitingStatusLabel("Writing response..."))
        assertEquals("Thinking…", waitingStatusLabel("Agent thinking..."))
    }

    @Test
    fun elapsedTimeAppearsOnlyAfterFiveSeconds() {
        assertNull(elapsedSecondsText(4_999L))
        assertEquals("5s", elapsedSecondsText(5_000L))
        assertEquals("12s", elapsedSecondsText(12_900L))
    }

    @Test
    fun unfinishedMarkdownDelimitersAreBuffered() {
        assertEquals("Visible text ", safeStreamingMarkdownPrefix("Visible text **unfinished bold"))
        assertEquals("Before ", safeStreamingMarkdownPrefix("Before `unfinished code"))
        assertEquals("Before list\n", safeStreamingMarkdownPrefix("Before list\n- "))
        assertEquals("Before code\n", safeStreamingMarkdownPrefix("Before code\n```kotlin\nval x = 1"))
    }

    @Test
    fun completedMarkdownIsReleasedWithoutChangingItsContent() {
        val markdown = "Text **bold**\n- item\n```kotlin\nval x = 1\n```"
        assertEquals(markdown, safeStreamingMarkdownPrefix(markdown))
    }

    @Test
    fun revealStepCatchesUpWithoutUnboundedPerFrameWork() {
        assertEquals(0, streamingRevealStep(0))
        assertEquals(1, streamingRevealStep(1))
        assertEquals(10, streamingRevealStep(30))
        assertEquals(96, streamingRevealStep(10_000))
    }

    @Test
    fun liveToolSummaryIncludesOnlyTheFilename() {
        assertEquals("Reading Main.kt", toolActionSummary("read", """{"path":"/workspace/src/Main.kt"}"""))
        assertEquals("Writing build.gradle.kts", toolActionSummary("write", """{"file_path":"app/build.gradle.kts"}"""))
        assertEquals("Running", toolActionSummary("bash", """{"command":"./gradlew test"}"""))
        assertEquals("Used 1 tool", usedToolsLabel(1))
        assertEquals("Used 3 tools", usedToolsLabel(3))
    }
}
