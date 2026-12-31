package com.sharencare.app.data.keystore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

private val Context.secureDataStore: DataStore<Preferences> by preferencesDataStore(name = "snc_secure")

@Singleton
class KeystoreRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val ANDROID_KEYSTORE = "AndroidKeyStore"
    private val KEY_ALIAS_DEVICE = "snc_device_key"
    private val KEY_ALIAS_SESSION = "snc_session_key"
    private val AES_GCM_NOPADDING = "AES/GCM/NoPadding"
    private val GCM_TAG_LENGTH = 128

    private val PREF_DEVICE_CODE = stringPreferencesKey("device_code")
    private val PREF_DEVICE_ID = stringPreferencesKey("device_id")
    private val PREF_DEVICE_NICKNAME = stringPreferencesKey("device_nickname")
    private val PREF_SESSION_TOKEN_ENC = stringPreferencesKey("session_token_enc")
    private val PREF_ONBOARDING_DONE = stringPreferencesKey("onboarding_done")

    // ----- Device Code -----

    suspend fun getDeviceCode(): String? =
        context.secureDataStore.data.map { it[PREF_DEVICE_CODE] }.first()

    suspend fun setDeviceCode(code: String) {
        context.secureDataStore.edit { it[PREF_DEVICE_CODE] = code }
    }

    suspend fun getDeviceId(): String? =
        context.secureDataStore.data.map { it[PREF_DEVICE_ID] }.first()

    suspend fun setDeviceId(id: String) {
        context.secureDataStore.edit { it[PREF_DEVICE_ID] = id }
    }

    suspend fun getDeviceNickname(): String =
        context.secureDataStore.data.map { it[PREF_DEVICE_NICKNAME] ?: "My Device" }.first()

    suspend fun setDeviceNickname(nickname: String) {
        context.secureDataStore.edit { it[PREF_DEVICE_NICKNAME] = nickname }
    }

    suspend fun isOnboardingDone(): Boolean =
        context.secureDataStore.data.map { it[PREF_ONBOARDING_DONE] == "true" }.first()

    suspend fun setOnboardingDone() {
        context.secureDataStore.edit { it[PREF_ONBOARDING_DONE] = "true" }
    }

    // ----- Session Token (AES-GCM encrypted in Keystore) -----

    suspend fun storeSessionToken(token: String) {
        ensureKeyExists(KEY_ALIAS_SESSION)
        val secretKey = getKey(KEY_ALIAS_SESSION)
        val cipher = Cipher.getInstance(AES_GCM_NOPADDING)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val combined = iv + encrypted
        val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
        context.secureDataStore.edit { it[PREF_SESSION_TOKEN_ENC] = encoded }
    }

    suspend fun getSessionToken(): String? {
        val encoded = context.secureDataStore.data.map { it[PREF_SESSION_TOKEN_ENC] }.first()
            ?: return null
        return try {
            ensureKeyExists(KEY_ALIAS_SESSION)
            val secretKey = getKey(KEY_ALIAS_SESSION)
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = combined.copyOfRange(0, 12)
            val encrypted = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance(AES_GCM_NOPADDING)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun clearSessionToken() {
        context.secureDataStore.edit { it.remove(PREF_SESSION_TOKEN_ENC) }
    }

    // ----- Device Fingerprint (for registration) -----

    fun generateDeviceFingerprint(): String {
        ensureKeyExists(KEY_ALIAS_DEVICE)
        val key = getKey(KEY_ALIAS_DEVICE)
        val encoded = Base64.encodeToString(key.encoded ?: ByteArray(32).also {
            SecureRandom().nextBytes(it)
        }, Base64.NO_WRAP)
        return encoded.take(44) // 256-bit key fingerprint
    }

    // ----- Helpers -----

    private fun ensureKeyExists(alias: String) {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).also { it.load(null) }
        if (!keyStore.containsAlias(alias)) {
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            keyGenerator.init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setUserAuthenticationRequired(false)
                    .build()
            )
            keyGenerator.generateKey()
        }
    }

    private fun getKey(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).also { it.load(null) }
        return (keyStore.getEntry(alias, null) as KeyStore.SecretKeyEntry).secretKey
    }
}
