package com.aeri.music.core.vault

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.aeri.music.core.model.GoogleSession
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore (AES-256-GCM) vault for Google sign-in cookies,
 * with resilient app-private SharedPreferences fallback so sessions survive APK updates
 * and OEM Keystore hiccups seamlessly.
 */
class SessionVault(context: Context) {
    private val file = File(context.filesDir, "aeri_session.enc")
    private val fallbackPrefs = context.getSharedPreferences("dmusic_session_backup", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Synchronized
    fun load(): GoogleSession? {
        // 1. Primary: hardware-backed AES-256-GCM file
        if (file.exists()) {
            val fromKeystore = runCatching {
                val raw = file.readText()
                val parts = raw.split(':', limit = 2)
                if (parts.size != 2) return@runCatching null
                val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                val plain = cipher.doFinal(encrypted).toString(Charsets.UTF_8)
                json.decodeFromString<GoogleSession>(plain)
            }.getOrNull()
            if (fromKeystore != null) return fromKeystore
        }

        // 2. Fallback: app-private SharedPreferences (survives APK updates if Keystore invalidates a key)
        val rawBackup = fallbackPrefs.getString(BACKUP_KEY, null) ?: return null
        val recovered = runCatching {
            val plain = String(Base64.decode(rawBackup, Base64.NO_WRAP), Charsets.UTF_8)
            json.decodeFromString<GoogleSession>(plain)
        }.getOrNull() ?: return null

        // Re-seed Keystore file silently if possible
        runCatching { writeKeystoreFile(recovered) }
        return recovered
    }

    @Synchronized
    fun save(session: GoogleSession): Boolean {
        val plain = json.encodeToString(GoogleSession.serializer(), session)
        val encodedBackup = Base64.encodeToString(plain.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val backupOk = fallbackPrefs.edit().putString(BACKUP_KEY, encodedBackup).commit()
        val keystoreOk = runCatching { writeKeystoreFile(session) }.getOrDefault(false)
        return keystoreOk || backupOk
    }

    @Synchronized
    fun clear() {
        file.delete()
        fallbackPrefs.edit().remove(BACKUP_KEY).commit()
    }

    private fun writeKeystoreFile(session: GoogleSession): Boolean {
        val plain = json.encodeToString(GoogleSession.serializer(), session).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val encrypted = Base64.encodeToString(cipher.doFinal(plain), Base64.NO_WRAP)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText("$iv:$encrypted")
        if (!tmp.renameTo(file)) {
            file.writeText("$iv:$encrypted")
            tmp.delete()
        }
        return true
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "aeri_music_session_key_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val BACKUP_KEY = "session_b64_v1"
    }
}
