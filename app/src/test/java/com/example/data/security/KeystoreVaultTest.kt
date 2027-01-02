package com.example.data.security

import android.content.Context
import android.content.ContextWrapper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KeystoreVaultTest {

    private fun testContext(dir: File): Context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
        override fun getFilesDir(): File = dir
    }

    @Test
    fun decryptionFailurePreservesEncryptedFileShowsErrorAndRefusesOverwrite() = runTest {
        val dir = Files.createTempDirectory("aircode-vault-test-").toFile()
        try {
            val kg = KeyGenerator.getInstance("AES").apply { init(256) }
            val key1 = kg.generateKey()
            val key2 = kg.generateKey()
            val ctx = testContext(dir)

            val vault1 = KeystoreVault(ctx) { key1 }
            vault1.saveCredential(ProviderCredential(providerId = "openai", apiKey = "sk-secret-1"))
            val encFile = File(dir, "aircode_credentials.enc")
            assertTrue(encFile.exists())
            val originalCiphertext = encFile.readText(Charsets.UTF_8)

            // Opening with wrong/unavailable key must fail cleanly, expose decryptionError, and keep file intact.
            val vaultWrongKey = KeystoreVault(ctx) { key2 }
            val loaded = vaultWrongKey.getAllCredentials()
            assertTrue(loaded.isEmpty())
            assertNotNull("decryptionError must be populated", vaultWrongKey.decryptionError.value)
            assertEquals(originalCiphertext, encFile.readText(Charsets.UTF_8))

            // Attempting to save a new credential while decryption failed must throw and NOT overwrite the file.
            val saveAttempt = runCatching {
                vaultWrongKey.saveCredential(ProviderCredential(providerId = "anthropic", apiKey = "sk-ant-new"))
            }
            assertTrue("saveCredential must refuse to overwrite corrupted vault", saveAttempt.isFailure)
            assertEquals(originalCiphertext, encFile.readText(Charsets.UTF_8))

            // Also verify corrupted payload bytes directly are preserved without being wiped.
            val corruptedBytes = "invalid-iv-no-colon-garbage"
            encFile.writeText(corruptedBytes, Charsets.UTF_8)
            val loadedCorrupted = vault1.getAllCredentials()
            assertTrue(loadedCorrupted.isEmpty())
            assertNotNull(vault1.decryptionError.value)
            assertEquals(corruptedBytes, encFile.readText(Charsets.UTF_8))

            val overwriteCorrupted = runCatching {
                vault1.saveCredential(ProviderCredential(providerId = "openai", apiKey = "sk-new"))
            }
            assertTrue(overwriteCorrupted.isFailure)
            assertEquals(corruptedBytes, encFile.readText(Charsets.UTF_8))

            // Explicit clearAll removes the file and resets the error.
            vault1.clearAll()
            assertTrue(!encFile.exists())
            assertNull(vault1.decryptionError.value)
        } finally {
            dir.deleteRecursively()
        }
    }
}
