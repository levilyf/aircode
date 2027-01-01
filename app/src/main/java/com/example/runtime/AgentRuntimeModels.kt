package com.example.runtime

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

data class ModelProviderDescriptor(
    val id: String,
    val displayName: String,
    val keyHint: String,
    val supportsCustomBaseUrl: Boolean = false,
    val defaultModels: List<String>
)

object ModelProvidersCatalog {
    val providers: List<ModelProviderDescriptor> = listOf(
        ModelProviderDescriptor(
            id = "anthropic",
            displayName = "Anthropic",
            keyHint = "sk-ant-...",
            defaultModels = listOf(
                "claude-sonnet-4-20250514",
                "claude-3-7-sonnet-20250219",
                "claude-3-5-haiku-latest",
                "claude-opus-4-20250514"
            )
        ),
        ModelProviderDescriptor(
            id = "openai",
            displayName = "OpenAI",
            keyHint = "sk-...",
            defaultModels = listOf(
                "gpt-4.1",
                "gpt-4.1-mini",
                "o4-mini",
                "o3"
            )
        ),
        ModelProviderDescriptor(
            id = "google",
            displayName = "Google Gemini",
            keyHint = "AIza...",
            defaultModels = listOf(
                "gemini-2.5-pro",
                "gemini-2.5-flash",
                "gemini-2.0-flash"
            )
        ),
        ModelProviderDescriptor(
            id = "openrouter",
            displayName = "OpenRouter",
            keyHint = "sk-or-...",
            defaultModels = listOf(
                "anthropic/claude-sonnet-4",
                "google/gemini-2.5-pro",
                "openai/gpt-4.1",
                "deepseek/deepseek-r1"
            )
        ),
        ModelProviderDescriptor(
            id = "groq",
            displayName = "Groq",
            keyHint = "gsk_...",
            defaultModels = listOf(
                "llama-3.3-70b-versatile",
                "deepseek-r1-distill-llama-70b",
                "qwen-qwq-32b"
            )
        ),
        ModelProviderDescriptor(
            id = "mistral",
            displayName = "Mistral",
            keyHint = "Mistral API Key",
            defaultModels = listOf(
                "devstral-small-2505",
                "codestral-latest",
                "mistral-large-latest"
            )
        ),
        ModelProviderDescriptor(
            id = "xai",
            displayName = "xAI (Grok)",
            keyHint = "xai-...",
            defaultModels = listOf(
                "grok-3",
                "grok-3-mini"
            )
        ),
        ModelProviderDescriptor(
            id = "deepseek",
            displayName = "DeepSeek",
            keyHint = "sk-...",
            defaultModels = listOf(
                "deepseek-chat",
                "deepseek-reasoner"
            )
        ),
        ModelProviderDescriptor(
            id = "openai-compatible",
            displayName = "Custom / OpenAI-Compatible",
            keyHint = "API key (optional for local)",
            supportsCustomBaseUrl = true,
            defaultModels = listOf("custom-model")
        )
    )

    fun findProvider(id: String): ModelProviderDescriptor =
        providers.firstOrNull { it.id == id } ?: providers.first()
}

enum class AgentRuntimeStatus {
    NOT_STARTED,
    EXTRACTING_ASSETS,
    STARTING_NODE,
    CONNECTING_IPC,
    READY,
    ERROR
}

@Serializable
data class AgentModelInfo(
    val id: String,
    val name: String = "",
    val provider: String,
    val reasoning: Boolean = false,
    val contextWindow: Int = 0,
    val hasAuth: Boolean = false,
    val input: List<String> = listOf("text"),
    val maxTokens: Int = 0,
    val cost: kotlinx.serialization.json.JsonObject? = null
)

/**
 * Image content accepted by Pi's prompt, steering, and follow-up APIs.
 * [data] is base64-encoded image bytes and [mimeType] is the original MIME type.
 */
data class AgentImageInput(
    val data: String,
    val mimeType: String
)

data class McpServerSecrets(
    val headers: Map<String, String> = emptyMap(),
    val env: Map<String, String> = emptyMap()
)

data class AgentApprovalRequest(
    val id: String,
    val taskId: String,
    val title: String,
    val message: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ExtensionUiPrompt(
    val requestId: String,
    val taskId: String,
    val method: String,
    val title: String,
    val options: List<String> = emptyList(),
    val placeholder: String = ""
)

data class ExtensionWorkspaceUiState(
    val taskId: String? = null,
    val statuses: Map<String, String> = emptyMap(),
    val widgets: Map<String, List<String>> = emptyMap(),
    val workingMessage: String? = null,
    val workingVisible: Boolean = true,
    val workingIndicator: String? = null,
    val hiddenThinkingLabel: String? = null,
    val customTitle: String? = null,
    val headerText: String? = null,
    val footerText: String? = null,
    val toolsExpanded: Boolean = false
)

data class PiSlashCommand(
    val name: String,
    val description: String,
    val source: String
)

data class ThinkingState(
    val currentLevel: String = "off",
    val availableLevels: List<String> = emptyList(),
    val supportsThinking: Boolean = false
)

data class SessionTreeNode(
    val id: String,
    val type: String,
    val label: String?,
    val preview: String,
    val timestamp: String?,
    val depth: Int,
    val isLeaf: Boolean
)

sealed interface AgentStreamEvent {
    /** Complete upstream Pi event, including event variants not yet interpreted by the Android UI. */
    data class PiEvent(val taskId: String, val type: String, val rawEvent: JsonObject) : AgentStreamEvent
    data class AgentStart(val taskId: String, val rawEvent: JsonObject? = null) : AgentStreamEvent
    data class AgentEnd(val taskId: String, val rawEvent: JsonObject? = null) : AgentStreamEvent
    data class PromptCompleted(val taskId: String, val isStreaming: Boolean = false, val rawEvent: JsonObject? = null) : AgentStreamEvent
    data class TurnStart(val taskId: String, val rawEvent: JsonObject? = null) : AgentStreamEvent
    data class TurnEnd(val taskId: String, val rawEvent: JsonObject? = null) : AgentStreamEvent
    data class TextDelta(val taskId: String, val delta: String, val rawEvent: JsonObject? = null) : AgentStreamEvent
    data class ThinkingDelta(val taskId: String, val delta: String, val rawEvent: JsonObject? = null) : AgentStreamEvent
    data class MessageEnd(
        val taskId: String,
        val role: String,
        val fullText: String,
        val errorMessage: String?,
        val rawMessage: JsonObject? = null
    ) : AgentStreamEvent
    data class ToolExecutionStart(
        val taskId: String,
        val toolCallId: String,
        val toolName: String,
        val argsSummary: String,
        val rawArgs: JsonObject? = null
    ) : AgentStreamEvent
    data class ToolExecutionUpdate(
        val taskId: String,
        val toolCallId: String,
        val toolName: String,
        val partialOutput: String,
        val rawPartialResult: JsonObject? = null
    ) : AgentStreamEvent
    data class ToolExecutionEnd(
        val taskId: String,
        val toolCallId: String,
        val toolName: String,
        val output: String,
        val isError: Boolean,
        val rawResult: JsonObject? = null
    ) : AgentStreamEvent
    data class ApprovalNeeded(val request: AgentApprovalRequest) : AgentStreamEvent
    data class ExtensionUiRequest(
        val taskId: String,
        val requestId: String,
        val method: String,
        val payload: JsonObject
    ) : AgentStreamEvent
    data class ExtensionNotify(val message: String, val notifyType: String?) : AgentStreamEvent
    data class RuntimeError(val taskId: String?, val error: String, val rawEvent: JsonObject? = null) : AgentStreamEvent
    data class SessionOpened(val taskId: String, val sessionId: String?, val sessionFile: String?) : AgentStreamEvent
}
