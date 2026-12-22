package com.example.pi

import kotlinx.serialization.Serializable

data class PiProviderDescriptor(
    val id: String,
    val displayName: String,
    val keyHint: String,
    val supportsCustomBaseUrl: Boolean = false,
    val defaultModels: List<String>
)

object PiProvidersCatalog {
    val providers: List<PiProviderDescriptor> = listOf(
        PiProviderDescriptor(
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
        PiProviderDescriptor(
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
        PiProviderDescriptor(
            id = "google",
            displayName = "Google Gemini",
            keyHint = "AIza...",
            defaultModels = listOf(
                "gemini-2.5-pro",
                "gemini-2.5-flash",
                "gemini-2.0-flash"
            )
        ),
        PiProviderDescriptor(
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
        PiProviderDescriptor(
            id = "groq",
            displayName = "Groq",
            keyHint = "gsk_...",
            defaultModels = listOf(
                "llama-3.3-70b-versatile",
                "deepseek-r1-distill-llama-70b",
                "qwen-qwq-32b"
            )
        ),
        PiProviderDescriptor(
            id = "mistral",
            displayName = "Mistral",
            keyHint = "Mistral API Key",
            defaultModels = listOf(
                "devstral-small-2505",
                "codestral-latest",
                "mistral-large-latest"
            )
        ),
        PiProviderDescriptor(
            id = "xai",
            displayName = "xAI (Grok)",
            keyHint = "xai-...",
            defaultModels = listOf(
                "grok-3",
                "grok-3-mini"
            )
        ),
        PiProviderDescriptor(
            id = "deepseek",
            displayName = "DeepSeek",
            keyHint = "sk-...",
            defaultModels = listOf(
                "deepseek-chat",
                "deepseek-reasoner"
            )
        ),
        PiProviderDescriptor(
            id = "openai-compatible",
            displayName = "Custom / OpenAI-Compatible",
            keyHint = "API key (optional for local)",
            supportsCustomBaseUrl = true,
            defaultModels = listOf("custom-model")
        )
    )

    fun findProvider(id: String): PiProviderDescriptor =
        providers.firstOrNull { it.id == id } ?: providers.first()
}

enum class PiRuntimeStatus {
    NOT_STARTED,
    EXTRACTING_ASSETS,
    STARTING_NODE,
    CONNECTING_IPC,
    READY,
    ERROR
}

@Serializable
data class PiModelInfo(
    val id: String,
    val name: String = "",
    val provider: String,
    val reasoning: Boolean = false,
    val contextWindow: Int = 0,
    val hasAuth: Boolean = false
)

data class PiApprovalRequest(
    val id: String,
    val taskId: String,
    val title: String,
    val message: String,
    val createdAt: Long = System.currentTimeMillis()
)

sealed interface PiStreamEvent {
    data class AgentStart(val taskId: String) : PiStreamEvent
    data class AgentEnd(val taskId: String) : PiStreamEvent
    data class TurnStart(val taskId: String) : PiStreamEvent
    data class TurnEnd(val taskId: String) : PiStreamEvent
    data class TextDelta(val taskId: String, val delta: String) : PiStreamEvent
    data class ThinkingDelta(val taskId: String, val delta: String) : PiStreamEvent
    data class MessageEnd(val taskId: String, val role: String, val fullText: String, val errorMessage: String?) : PiStreamEvent
    data class ToolExecutionStart(
        val taskId: String,
        val toolCallId: String,
        val toolName: String,
        val argsSummary: String
    ) : PiStreamEvent
    data class ToolExecutionUpdate(
        val taskId: String,
        val toolCallId: String,
        val toolName: String,
        val partialOutput: String
    ) : PiStreamEvent
    data class ToolExecutionEnd(
        val taskId: String,
        val toolCallId: String,
        val toolName: String,
        val output: String,
        val isError: Boolean
    ) : PiStreamEvent
    data class ApprovalNeeded(val request: PiApprovalRequest) : PiStreamEvent
    data class ExtensionNotify(val message: String, val notifyType: String?) : PiStreamEvent
    data class RuntimeError(val taskId: String?, val error: String) : PiStreamEvent
    data class SessionOpened(val taskId: String, val sessionId: String?, val sessionFile: String?) : PiStreamEvent
}
