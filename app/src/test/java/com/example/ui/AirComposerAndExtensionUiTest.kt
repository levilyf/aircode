package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.local.AgentTaskEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.TaskStatus
import com.example.data.security.ComposerMode
import com.example.runtime.ExtensionUiPrompt
import com.example.runtime.ExtensionWorkspaceUiState
import com.example.runtime.ThinkingState
import com.example.ui.components.AirComposer
import com.example.ui.screens.AgentWorkspaceScreen
import com.example.ui.theme.AirCodeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AirComposerAndExtensionUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun composerTogglesSteerQueueAndThinkingLevelChip() {
        var queueMode = false
        var selectedLevel = "medium"

        composeRule.setContent {
            AirCodeTheme {
                AirComposer(
                    value = "Check tests",
                    onValueChange = {},
                    modelLabel = "Claude Sonnet",
                    mode = ComposerMode.AUTO_EDIT,
                    onModeChange = {},
                    onModelClick = {},
                    onAction = {},
                    onSend = {},
                    onStop = {},
                    running = true,
                    supportsThinking = true,
                    thinkingLevel = selectedLevel,
                    availableThinkingLevels = listOf("off", "low", "medium", "high"),
                    onSelectThinkingLevel = { selectedLevel = it },
                    queueFollowUpMode = queueMode,
                    onToggleQueueFollowUpMode = { queueMode = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("air_composer_queue_mode_toggle").assertIsDisplayed().performClick()
        assertEquals(true, queueMode)

        composeRule.onNodeWithTag("air_composer_thinking_chip").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("High").performClick()
        assertEquals("high", selectedLevel)
    }

    @Test
    fun extensionSelectAndInputModalsDispatchUserChoices() {
        var respondedId = ""
        var respondedValue: String? = null
        var respondedCancel = true
        var activePrompt: ExtensionUiPrompt? = ExtensionUiPrompt(
            requestId = "ext-req-1",
            taskId = "t1",
            method = "select",
            title = "Select Runtime Target",
            options = listOf("Debug", "Release")
        )

        composeRule.setContent {
            AirCodeTheme {
                AgentWorkspaceScreen(
                    task = AgentTaskEntity(
                        id = "t1",
                        projectId = "p1",
                        title = "Test Task",
                        status = TaskStatus.IDLE,
                        providerId = "openai",
                        modelId = "gpt-4.1"
                    ),
                    project = ProjectEntity(id = "p1", name = "App", rootPath = "/tmp/app"),
                    timeline = emptyList(),
                    pendingApproval = null,
                    activeExtensionPrompt = activePrompt,
                    extensionUiState = ExtensionWorkspaceUiState(
                        taskId = "t1",
                        statuses = mapOf("sync" to "Pi Ready")
                    ),
                    thinkingState = ThinkingState("medium", listOf("off", "medium", "high"), supportsThinking = true),
                    composerMode = ComposerMode.AUTO_EDIT,
                    diffReport = null,
                    onBack = {},
                    onSendFollowUp = { _, _ -> },
                    onUpdateComposerMode = {},
                    onAttachmentError = {},
                    onStopRun = {},
                    onApprove = { _, _ -> },
                    onRespondExtensionPrompt = { id, value, cancelled ->
                        respondedId = id
                        respondedValue = value
                        respondedCancel = cancelled
                    },
                    onOpenReviewChanges = {},
                    onOpenExplorer = {},
                    onOpenEditor = {},
                    onOpenTerminal = {},
                    onTogglePin = {},
                    onRenameTask = {},
                    onArchiveTask = {},
                    onDeleteTask = {},
                    onOpenSubagents = {},
                    onListProjectFiles = { emptyList() },
                    selectedProviderId = "openai",
                    selectedModelId = "gpt-4.1",
                    availableModels = emptyList(),
                    credentials = emptyMap(),
                    onSelectModel = { _, _ -> },
                    onOpenModelSettings = {},
                    onStartNewConversation = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("sync: Pi Ready").assertExists()
        composeRule.onNodeWithTag("extension_ui_prompt_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Release").assertIsDisplayed().performClick()
        assertEquals("ext-req-1", respondedId)
        assertEquals("Release", respondedValue)
        assertEquals(false, respondedCancel)
    }

    @Test
    fun extensionInputModalSubmitsText() {
        var submitted: String? = null

        composeRule.setContent {
            AirCodeTheme {
                AgentWorkspaceScreen(
                    task = AgentTaskEntity(
                        id = "t1",
                        projectId = "p1",
                        title = "Input Task",
                        status = TaskStatus.IDLE,
                        providerId = "openai",
                        modelId = "gpt-4.1"
                    ),
                    project = ProjectEntity(id = "p1", name = "App", rootPath = "/tmp/app"),
                    timeline = emptyList(),
                    pendingApproval = null,
                    activeExtensionPrompt = ExtensionUiPrompt(
                        requestId = "ext-input-1",
                        taskId = "t1",
                        method = "input",
                        title = "Enter Tag",
                        placeholder = "v1.0.0"
                    ),
                    composerMode = ComposerMode.AUTO_EDIT,
                    diffReport = null,
                    onBack = {},
                    onSendFollowUp = { _, _ -> },
                    onUpdateComposerMode = {},
                    onAttachmentError = {},
                    onStopRun = {},
                    onApprove = { _, _ -> },
                    onRespondExtensionPrompt = { _, value, cancelled ->
                        if (!cancelled) submitted = value
                    },
                    onOpenReviewChanges = {},
                    onOpenExplorer = {},
                    onOpenEditor = {},
                    onOpenTerminal = {},
                    onTogglePin = {},
                    onRenameTask = {},
                    onArchiveTask = {},
                    onDeleteTask = {},
                    onOpenSubagents = {},
                    onListProjectFiles = { emptyList() },
                    selectedProviderId = "openai",
                    selectedModelId = "gpt-4.1",
                    availableModels = emptyList(),
                    credentials = emptyMap(),
                    onSelectModel = { _, _ -> },
                    onOpenModelSettings = {},
                    onStartNewConversation = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("extension_ui_text_input").performTextInput("v2.1.0")
        composeRule.onNodeWithTag("extension_ui_submit_button").performClick()
        assertEquals("v2.1.0", submitted)
    }
}
