package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface AirCodeRoute {
    @Serializable
    data object Home : AirCodeRoute

    @Serializable
    data object Profile : AirCodeRoute

    @Serializable
    data object Projects : AirCodeRoute

    @Serializable
    data object ArchivedConversations : AirCodeRoute

    @Serializable
    data object Settings : AirCodeRoute

    @Serializable
    data class NewTask(val initialPrompt: String = "", val projectId: String? = null) : AirCodeRoute

    @Serializable
    data class AgentWorkspace(val taskId: String) : AirCodeRoute

    @Serializable
    data class Subagents(val taskId: String) : AirCodeRoute

    @Serializable
    data class ProjectExplorer(val projectId: String) : AirCodeRoute

    @Serializable
    data class CodeEditor(val projectId: String, val initialFilePath: String? = null) : AirCodeRoute

    @Serializable
    data class Terminal(val projectId: String) : AirCodeRoute

    @Serializable
    data class ReviewChanges(val projectId: String, val taskId: String? = null) : AirCodeRoute

    @Serializable
    data class Marketplace(val initialTab: String = "discover") : AirCodeRoute
}
