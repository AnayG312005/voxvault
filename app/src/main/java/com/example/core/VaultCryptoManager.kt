package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

private val Context.voxPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "voxvault_secure_prefs")

data class EncryptedPayload(val cipherText: String, val iv: String)

data class SecuritySettings(
    val hasVaultPin: Boolean = false,
    val hasPattern: Boolean = false,
    val biometricEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val lockTimeoutMinutes: Int = 5,
    val preferredLang: String = "en-IN",
    val ttsEnabled: Boolean = true
)

class VaultCryptoManager(private val context: Context) {

    private companion object {
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "voxvault_master_aes_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
        const val PBKDF2_ITERATIONS = 120_000
        const val PBKDF2_KEY_BITS = 256

        val KEY_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val KEY_PIN_SALT = stringPreferencesKey("vault_pin_salt")
        val KEY_PATTERN_HASH = stringPreferencesKey("vault_pattern_hash")
        val KEY_PATTERN_SALT = stringPreferencesKey("vault_pattern_salt")
        val KEY_BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val KEY_APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val KEY_LOCK_TIMEOUT = intPreferencesKey("lock_timeout_minutes")
        val KEY_LANG = stringPreferencesKey("preferred_lang")
        val KEY_TTS = booleanPreferencesKey("tts_enabled")
    }

    val settingsFlow: Flow<SecuritySettings> = context.voxPrefsDataStore.data.map { prefs ->
        SecuritySettings(
            hasVaultPin = !prefs[KEY_PIN_HASH].isNullOrBlank(),
            hasPattern = !prefs[KEY_PATTERN_HASH].isNullOrBlank(),
            biometricEnabled = prefs[KEY_BIOMETRIC] ?: true,
            appLockEnabled = prefs[KEY_APP_LOCK] ?: false,
            lockTimeoutMinutes = prefs[KEY_LOCK_TIMEOUT] ?: 5,
            preferredLang = prefs[KEY_LANG] ?: "en-IN",
            ttsEnabled = prefs[KEY_TTS] ?: true
        )
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encrypt(plainText: String): EncryptedPayload {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            cipherText = Base64.encodeToString(cipherBytes, Base64.NO_WRAP),
            iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        )
    }

    fun decrypt(cipherText: String, iv: String): String {
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val ivBytes = Base64.decode(iv, Base64.NO_WRAP)
            val cipherBytes = Base64.decode(cipherText, Base64.NO_WRAP)
            val spec = GCMParameterSpec(GCM_TAG_BITS, ivBytes)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), spec)
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            "Unable to decrypt on this device key."
        }
    }

    suspend fun setVaultPin(pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashSecret(pin, salt)
        context.voxPrefsDataStore.edit { prefs ->
            prefs[KEY_PIN_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
            prefs[KEY_PIN_HASH] = Base64.encodeToString(hash, Base64.NO_WRAP)
        }
    }

    suspend fun verifyVaultPin(pin: String): Boolean {
        val prefs = context.voxPrefsDataStore.data.first()
        val storedSalt = prefs[KEY_PIN_SALT] ?: return false
        val storedHash = prefs[KEY_PIN_HASH] ?: return false
        val saltBytes = Base64.decode(storedSalt, Base64.NO_WRAP)
        val expectedBytes = Base64.decode(storedHash, Base64.NO_WRAP)
        return MessageDigest.isEqual(expectedBytes, hashSecret(pin, saltBytes))
    }

    suspend fun setPattern(patternSeq: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashSecret(patternSeq, salt)
        context.voxPrefsDataStore.edit { prefs ->
            prefs[KEY_PATTERN_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
            prefs[KEY_PATTERN_HASH] = Base64.encodeToString(hash, Base64.NO_WRAP)
        }
    }

    suspend fun verifyPattern(patternSeq: String): Boolean {
        val prefs = context.voxPrefsDataStore.data.first()
        val storedSalt = prefs[KEY_PATTERN_SALT] ?: return false
        val storedHash = prefs[KEY_PATTERN_HASH] ?: return false
        val saltBytes = Base64.decode(storedSalt, Base64.NO_WRAP)
        val expectedBytes = Base64.decode(storedHash, Base64.NO_WRAP)
        return MessageDigest.isEqual(expectedBytes, hashSecret(patternSeq, saltBytes))
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.voxPrefsDataStore.edit { it[KEY_BIOMETRIC] = enabled }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.voxPrefsDataStore.edit { it[KEY_APP_LOCK] = enabled }
    }

    suspend fun setLockTimeoutMinutes(minutes: Int) {
        context.voxPrefsDataStore.edit { it[KEY_LOCK_TIMEOUT] = minutes.coerceIn(0, 1440) }
    }

    suspend fun setPreferredLang(lang: String) {
        val normalized = if (lang == "hi-IN") "hi-IN" else "en-IN"
        context.voxPrefsDataStore.edit { it[KEY_LANG] = normalized }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.voxPrefsDataStore.edit { it[KEY_TTS] = enabled }
    }

    private fun hashSecret(secret: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        return SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
    }
}
