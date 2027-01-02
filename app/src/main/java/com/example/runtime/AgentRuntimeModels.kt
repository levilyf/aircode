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
            id = "cerebras",
            displayName = "Cerebras",
            keyHint = "csk-...",
            defaultModels = listOf("llama-3.3-70b", "qwen-3-32b")
        ),
        ModelProviderDescriptor(
            id = "fireworks",
            displayName = "Fireworks AI",
            keyHint = "fw_...",
            defaultModels = listOf("accounts/fireworks/models/deepseek-r1")
        ),
        ModelProviderDescriptor(
            id = "huggingface",
            displayName = "Hugging Face",
            keyHint = "hf_...",
            supportsCustomBaseUrl = true,
            defaultModels = listOf("Qwen/Qwen2.5-Coder-32B-Instruct")
        ),
        ModelProviderDescriptor(
            id = "moonshotai",
            displayName = "Moonshot AI",
            keyHint = "sk-...",
            defaultModels = listOf("kimi-k2-0711-preview")
        ),
        ModelProviderDescriptor(
            id = "kimi-coding",
            displayName = "Kimi For Coding",
            keyHint = "sk-kimi-...",
            defaultModels = listOf("k2p5")
        ),
        ModelProviderDescriptor(
            id = "minimax",
            displayName = "MiniMax",
            keyHint = "MiniMax API Key",
            defaultModels = listOf("MiniMax-M1")
        ),
        ModelProviderDescriptor(
            id = "zai",
            displayName = "ZAI",
            keyHint = "ZAI API Key",
            defaultModels = listOf("glm-4.5")
        ),
        ModelProviderDescriptor(
            id = "xiaomi",
            displayName = "Xiaomi MiMo",
            keyHint = "Xiaomi API Key",
            defaultModels = listOf("mimo-v2-flash")
        ),
        ModelProviderDescriptor(
            id = "opencode",
            displayName = "OpenCode Zen",
            keyHint = "OpenCode API Key",
            defaultModels = listOf("claude-sonnet-4")
        ),
        ModelProviderDescriptor(
            id = "cloudflare-ai-gateway",
            displayName = "Cloudflare AI Gateway",
            keyHint = "CF Gateway Token",
            supportsCustomBaseUrl = true,
            defaultModels = listOf("anthropic/claude-sonnet-4")
        ),
        ModelProviderDescriptor(
            id = "vercel-ai-gateway",
            displayName = "Vercel AI Gateway",
            keyHint = "Vercel AI Key",
            supportsCustomBaseUrl = true,
            defaultModels = listOf("anthropic/claude-sonnet-4")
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
    STOPPING,
    STOPPED,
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
 * Reported token usage and USD cost from a completed turn.
 * Values remain null when a provider omits usage or cost metadata instead of fabricating zero.
 */
data class AgentMessageUsage(
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val cacheReadTokens: Int? = null,
    val cacheWriteTokens: Int? = null,
    val totalTokens: Int? = null,
    val totalCostUsd: Double? = null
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
    val env: Map<String, String> = emptyMap(),
    val oauthClientSecret: String? = null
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
    val placeholder: String = "",
    val prefill: String = ""
)

data class EditorBridgeUpdate(
    val taskId: String,
    val method: String,
    val text: String,
    val selectionStart: Int? = null,
    val selectionEnd: Int? = null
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
    val source: String,
    val support: String = "supported"
)

data class PiExtensionShortcut(
    val key: String,
    val description: String,
    val extensionPath: String? = null
)

data class ThinkingState(
    val currentLevel: String = "off",
    val availableLevels: List<String> = emptyList(),
    val supportsThinking: Boolean = false
)

data class PiCompactionSettings(
    val enabled: Boolean = true,
    val reserveTokens: Int = 16384,
    val keepRecentTokens: Int = 20000
)

data class PiLoadedExtensionInfo(
    val path: String,
    val resolvedPath: String,
    val toolCount: Int = 0,
    val commandCount: Int = 0,
    val shortcutCount: Int = 0,
    val internal: Boolean = false
)

data class PiRuntimeDiagnostics(
    val protocolVersion: Int = 1,
    val piVersion: String = "1.12.0",
    val nodeVersion: String = "",
    val pid: Int = 0,
    val isStreaming: Boolean = false,
    val loadedExtensions: List<PiLoadedExtensionInfo> = emptyList(),
    val disabledExtensions: List<String> = emptyList(),
    val extensionErrors: List<String> = emptyList(),
    val extensionCompatibilityWarnings: List<String> = emptyList(),
    val skillDiagnostics: List<String> = emptyList(),
    val mcpDiagnostics: List<String> = emptyList(),
    val settingsErrors: List<String> = emptyList()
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
        val rawMessage: JsonObject? = null,
        val usage: AgentMessageUsage? = null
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
    data class ExtensionError(
        val taskId: String?,
        val error: String,
        val extensionPath: String? = null,
        val eventName: String? = null,
        val rawEvent: JsonObject? = null
    ) : AgentStreamEvent
    data class RuntimeError(val taskId: String?, val error: String, val rawEvent: JsonObject? = null) : AgentStreamEvent
    data class SessionOpened(val taskId: String, val sessionId: String?, val sessionFile: String?) : AgentStreamEvent
    data class McpOAuthStateChanged(val states: JsonObject) : AgentStreamEvent
    data class McpServersStatus(val servers: kotlinx.serialization.json.JsonArray) : AgentStreamEvent
}
