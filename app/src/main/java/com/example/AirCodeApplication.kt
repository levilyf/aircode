package com.example

import android.app.Application
import com.example.data.local.AirCodeDatabase
import com.example.data.security.KeystoreVault
import com.example.data.security.SettingsRepository
import com.example.domain.AgentCoordinator
import com.example.marketplace.MarketplaceRepository
import com.example.runtime.EmbeddedAgentRuntime
import com.example.domain.AgentRuntime
import com.example.service.AgentNotificationHelper
import com.example.workspace.GitDiffEngine
import com.example.workspace.TerminalSessionManager
import com.example.workspace.WorkspaceManager

class AirCodeApplication : Application() {
    lateinit var database: AirCodeDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var keystoreVault: KeystoreVault
        private set
    lateinit var workspaceManager: WorkspaceManager
        private set
    lateinit var gitDiffEngine: GitDiffEngine
        private set
    lateinit var terminalSessionManager: TerminalSessionManager
        private set
    lateinit var agentRuntime: AgentRuntime
        private set
    lateinit var agentCoordinator: AgentCoordinator
        private set
    lateinit var marketplaceRepository: MarketplaceRepository
        private set

    override fun onCreate() {
        super.onCreate()
        AgentNotificationHelper.ensureChannel(this)
        database = AirCodeDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        keystoreVault = KeystoreVault(this)
        workspaceManager = WorkspaceManager(this)
        gitDiffEngine = GitDiffEngine()
        terminalSessionManager = TerminalSessionManager()
        agentRuntime = EmbeddedAgentRuntime(this)
        marketplaceRepository = MarketplaceRepository(
            context = this,
            agentRuntime = agentRuntime
        )
        agentCoordinator = AgentCoordinator(
            context = this,
            projectDao = database.projectDao(),
            taskDao = database.agentTaskDao(),
            timelineDao = database.chatTimelineDao(),
            settingsRepository = settingsRepository,
            keystoreVault = keystoreVault,
            agentRuntime = agentRuntime,
            diffEngine = gitDiffEngine,
            mcpSecretsProvider = { marketplaceRepository.getFreshRuntimeSecretsSnapshot() },
            mcpOAuthStatesProvider = { marketplaceRepository.getPiOAuthStatesSnapshot() }
        )
    }
}
