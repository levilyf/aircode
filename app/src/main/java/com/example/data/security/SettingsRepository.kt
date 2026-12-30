package com.example.data.security

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "aircode_settings")

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class ComposerMode(val label: String) {
    ASK("Ask"),
    AUTO_EDIT("Auto-edit"),
    PLAN("Plan"),
    AUTO("Auto")
}

enum class ApprovalPolicy(val wireValue: String, val label: String, val description: String) {
    ASK_BASH("ask_bash", "Approve shell commands", "Prompt before running bash commands; allow file reads/edits automatically"),
    ASK_ALL("ask_all", "Approve shell & file edits", "Prompt before every bash execution, file write, or file edit"),
    AUTO_ALL("auto_all", "Autonomous (No prompts)", "Allow Pi to run tools without confirmation prompts")
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val editorFontSizeSp: Int = 13,
    val editorTabSize: Int = 4,
    val editorWordWrap: Boolean = true,
    val editorLineNumbers: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val approvalPolicy: ApprovalPolicy = ApprovalPolicy.ASK_BASH,
    val composerMode: ComposerMode = ComposerMode.AUTO_EDIT,
    val selectedProviderId: String = "anthropic",
    val selectedModelId: String = "claude-sonnet-4-20250514",
    val activeProjectId: String? = null
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_SIZE = intPreferencesKey("editor_font_size")
        val TAB_SIZE = intPreferencesKey("editor_tab_size")
        val WORD_WRAP = booleanPreferencesKey("editor_word_wrap")
        val LINE_NUMBERS = booleanPreferencesKey("editor_line_numbers")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val APPROVAL_POLICY = stringPreferencesKey("approval_policy")
        val COMPOSER_MODE = stringPreferencesKey("composer_mode")
        val PRE_PLAN_MODE = stringPreferencesKey("pre_plan_mode")
        val PROVIDER_ID = stringPreferencesKey("selected_provider_id")
        val MODEL_ID = stringPreferencesKey("selected_model_id")
        val ACTIVE_PROJECT_ID = stringPreferencesKey("active_project_id")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            editorFontSizeSp = prefs[Keys.FONT_SIZE] ?: 13,
            editorTabSize = prefs[Keys.TAB_SIZE] ?: 4,
            editorWordWrap = prefs[Keys.WORD_WRAP] ?: true,
            editorLineNumbers = prefs[Keys.LINE_NUMBERS] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
            approvalPolicy = prefs[Keys.APPROVAL_POLICY]?.let { runCatching { ApprovalPolicy.valueOf(it) }.getOrNull() } ?: ApprovalPolicy.ASK_BASH,
            composerMode = prefs[Keys.COMPOSER_MODE]?.let { runCatching { ComposerMode.valueOf(it) }.getOrNull() } ?: ComposerMode.AUTO_EDIT,
            selectedProviderId = prefs[Keys.PROVIDER_ID] ?: "anthropic",
            selectedModelId = prefs[Keys.MODEL_ID] ?: "claude-sonnet-4-20250514",
            activeProjectId = prefs[Keys.ACTIVE_PROJECT_ID]
        )
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun updateEditorFontSize(sizeSp: Int) {
        context.settingsDataStore.edit { it[Keys.FONT_SIZE] = sizeSp.coerceIn(10, 22) }
    }

    suspend fun updateEditorTabSize(tabSize: Int) {
        context.settingsDataStore.edit { it[Keys.TAB_SIZE] = tabSize.coerceIn(2, 8) }
    }

    suspend fun updateWordWrap(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WORD_WRAP] = enabled }
    }

    suspend fun updateLineNumbers(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.LINE_NUMBERS] = enabled }
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    }

    suspend fun updateComposerMode(mode: ComposerMode) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[Keys.COMPOSER_MODE]?.let { runCatching { ComposerMode.valueOf(it) }.getOrNull() } ?: ComposerMode.AUTO_EDIT
            if (mode == ComposerMode.PLAN && current != ComposerMode.PLAN) {
                prefs[Keys.PRE_PLAN_MODE] = current.name
            } else if (mode != ComposerMode.PLAN) {
                prefs.remove(Keys.PRE_PLAN_MODE)
            }
            prefs[Keys.COMPOSER_MODE] = mode.name
            prefs[Keys.APPROVAL_POLICY] = approvalPolicyFor(mode).name
        }
    }

    suspend fun approvePlan(): ComposerMode {
        var restoredMode = ComposerMode.AUTO_EDIT
        context.settingsDataStore.edit { prefs ->
            restoredMode = prefs[Keys.PRE_PLAN_MODE]?.let { runCatching { ComposerMode.valueOf(it) }.getOrNull() }
                ?.takeIf { it != ComposerMode.PLAN } ?: ComposerMode.AUTO_EDIT
            prefs[Keys.COMPOSER_MODE] = restoredMode.name
            prefs[Keys.APPROVAL_POLICY] = approvalPolicyFor(restoredMode).name
            prefs.remove(Keys.PRE_PLAN_MODE)
        }
        return restoredMode
    }

    private fun approvalPolicyFor(mode: ComposerMode): ApprovalPolicy = when (mode) {
        ComposerMode.ASK, ComposerMode.PLAN -> ApprovalPolicy.ASK_ALL
        ComposerMode.AUTO_EDIT -> ApprovalPolicy.ASK_BASH
        ComposerMode.AUTO -> ApprovalPolicy.AUTO_ALL
    }

    suspend fun updateApprovalPolicy(policy: ApprovalPolicy) {
        context.settingsDataStore.edit { it[Keys.APPROVAL_POLICY] = policy.name }
    }

    suspend fun updateSelectedModel(providerId: String, modelId: String) {
        context.settingsDataStore.edit {
            it[Keys.PROVIDER_ID] = providerId
            it[Keys.MODEL_ID] = modelId
        }
    }

    suspend fun updateActiveProjectId(projectId: String?) {
        context.settingsDataStore.edit {
            if (projectId == null) it.remove(Keys.ACTIVE_PROJECT_ID) else it[Keys.ACTIVE_PROJECT_ID] = projectId
        }
    }
}
