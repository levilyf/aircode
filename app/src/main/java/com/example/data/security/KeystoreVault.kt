package com.example.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
data class ProviderCredential(
    val providerId: String,
    val apiKey: String = "",
    val baseUrl: String = "",
    val customModelId: String = "",
    val customSupportsReasoning: Boolean = false,
    val customSupportsImages: Boolean = false,
    val customContextWindow: Int = 128000,
    val customMaxTokens: Int = 8192,
    val customHeaders: Map<String, String> = emptyMap(),
    val customCompatJson: String = ""
)

/**
 * Encrypts and persists model provider API keys using an AES-256-GCM key
 * held exclusively inside AndroidKeyStore. Plaintext keys are never written to disk
 * or included in logs.
 */
open class KeystoreVault(
    context: Context,
    private val keyProvider: (() -> SecretKey)? = null
) {
    private val vaultFile = File(context.filesDir, "aircode_credentials.enc")
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private sealed interface VaultReadOutcome {
        data class Success(val map: Map<String, ProviderCredential>) : VaultReadOutcome
        data class Failed(val errorMessage: String) : VaultReadOutcome
    }

    private val _decryptionError = MutableStateFlow<String?>(null)
    open val decryptionError: StateFlow<String?> = _decryptionError.asStateFlow()

    @Volatile
    private var lockedDueToError = false

    private fun resolveSecretKey(): SecretKey = keyProvider?.invoke() ?: getOrCreateKey()

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    open suspend fun getAllCredentials(): Map<String, ProviderCredential> = mutex.withLock {
        withContext(Dispatchers.IO) {
            when (val outcome = readVaultOutcomeLocked()) {
                is VaultReadOutcome.Success -> outcome.map
                is VaultReadOutcome.Failed -> emptyMap()
            }
        }
    }

    open suspend fun saveCredential(credential: ProviderCredential) = mutex.withLock {
        withContext(Dispatchers.IO) {
            when (val outcome = readVaultOutcomeLocked()) {
                is VaultReadOutcome.Failed -> throw IllegalStateException(outcome.errorMessage)
                is VaultReadOutcome.Success -> {
                    val current = outcome.map.toMutableMap()
                    if (credential.apiKey.isBlank() &&
                        credential.baseUrl.isBlank() &&
                        credential.customModelId.isBlank() &&
                        credential.customHeaders.isEmpty() &&
                        credential.customCompatJson.isBlank()
                    ) {
                        current.remove(credential.providerId)
                    } else {
                        current[credential.providerId] = credential
                    }
                    writeLocked(current)
                }
            }
        }
    }

    open suspend fun clearAll() = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (vaultFile.exists()) vaultFile.delete()
            lockedDueToError = false
            _decryptionError.value = null
        }
    }

    private fun readVaultOutcomeLocked(): VaultReadOutcome {
        if (!vaultFile.exists()) {
            lockedDueToError = false
            _decryptionError.value = null
            return VaultReadOutcome.Success(emptyMap())
        }
        return runCatching {
            val payload = vaultFile.readText(Charsets.UTF_8)
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) {
                throw IllegalStateException("Malformed encrypted vault header")
            }
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, resolveSecretKey(), GCMParameterSpec(128, iv))
            val plaintext = cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
            json.decodeFromString<Map<String, ProviderCredential>>(plaintext)
        }.fold(
            onSuccess = { map ->
                lockedDueToError = false
                _decryptionError.value = null
                VaultReadOutcome.Success(map)
            },
            onFailure = { error ->
                val detail = error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName
                val msg = "Could not decrypt saved API keys ($detail). The encrypted file was kept intact and will not be overwritten."
                lockedDueToError = true
                _decryptionError.value = msg
                VaultReadOutcome.Failed(msg)
            }
        )
    }

    private fun writeLocked(map: Map<String, ProviderCredential>) {
        if (lockedDueToError) {
            throw IllegalStateException(_decryptionError.value ?: "Encrypted credentials file could not be decrypted.")
        }
        val plaintext = json.encodeToString(map).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, resolveSecretKey())
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(cipher.doFinal(plaintext), Base64.NO_WRAP)
        vaultFile.writeText("$ivB64:$ctB64", Charsets.UTF_8)
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "aircode_provider_vault_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
