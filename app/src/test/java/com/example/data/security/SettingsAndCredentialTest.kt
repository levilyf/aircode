package com.example.data.security

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsAndCredentialTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun providerCredentialPreservesCustomCapabilitiesAndDecodesLegacyJson() {
        val legacyJson = """{"providerId":"openai-compatible","apiKey":"k","baseUrl":"http://localhost:8000/v1","customModelId":"local-coder"}"""
        val legacy = json.decodeFromString<ProviderCredential>(legacyJson)
        assertEquals("openai-compatible", legacy.providerId)
        assertEquals("local-coder", legacy.customModelId)
        assertFalse(legacy.customSupportsReasoning)
        assertFalse(legacy.customSupportsImages)
        assertEquals(128000, legacy.customContextWindow)
        assertEquals(8192, legacy.customMaxTokens)

        val rich = ProviderCredential(
            providerId = "openai-compatible",
            apiKey = "secret",
            baseUrl = "https://api.example.com/v1",
            customModelId = "qwen-vl-thinking",
            customSupportsReasoning = true,
            customSupportsImages = true,
            customContextWindow = 262144,
            customMaxTokens = 16384
        )
        val roundTrip = json.decodeFromString<ProviderCredential>(json.encodeToString(rich))
        assertEquals(rich, roundTrip)
    }

    @Test
    fun planModeStoresAndRestoresPriorComposerModeAndMapsApprovalPolicy() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)

        repo.updateComposerMode(ComposerMode.AUTO)
        assertEquals(ComposerMode.AUTO, repo.settingsFlow.first().composerMode)
        assertEquals(ApprovalPolicy.AUTO_ALL, repo.settingsFlow.first().approvalPolicy)

        repo.updateComposerMode(ComposerMode.PLAN)
        val inPlan = repo.settingsFlow.first()
        assertEquals(ComposerMode.PLAN, inPlan.composerMode)
        assertEquals(ApprovalPolicy.ASK_ALL, inPlan.approvalPolicy)

        val restored = repo.approvePlan()
        assertEquals(ComposerMode.AUTO, restored)
        val afterPlan = repo.settingsFlow.first()
        assertEquals(ComposerMode.AUTO, afterPlan.composerMode)
        assertEquals(ApprovalPolicy.AUTO_ALL, afterPlan.approvalPolicy)
    }

    @Test
    fun settingsRepositoryClampsFontSizeAndPersistsModelAndProject() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)

        repo.updateThemeMode(ThemeMode.DARK)
        repo.updateEditorFontSize(40)
        repo.updateSelectedModel("openai", "gpt-4.1")
        repo.updateActiveProjectId("proj-42")

        val s = repo.settingsFlow.first()
        assertEquals(ThemeMode.DARK, s.themeMode)
        assertEquals(22, s.editorFontSizeSp)
        assertEquals("openai", s.selectedProviderId)
        assertEquals("gpt-4.1", s.selectedModelId)
        assertEquals("proj-42", s.activeProjectId)

        repo.updateActiveProjectId(null)
        assertNull(repo.settingsFlow.first().activeProjectId)
    }
}
