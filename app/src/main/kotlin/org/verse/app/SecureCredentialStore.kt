package org.verse.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Secret keys stored exclusively in AES-256-GCM ciphertext backed by Android Keystore. */
object CredentialKey {
    const val OPENAI_API_KEY = "openai_api_key"
    const val AZURE_API_KEY = "azure_api_key"
    const val GOOGLE_API_KEY = "google_api_key"
    const val DEEPL_API_KEY = "deepl_api_key"
    const val YOUDAO_APP_SECRET = "youdao_app_secret"
    const val LIBRE_API_KEY = "libre_api_key"
    const val WEBDAV_PASSWORD = "webdav_password"
}

interface AeadCipher {
    fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray
    fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray
}

/**
 * AES-256-GCM AEAD cipher backed by hardware-isolated Android Keystore (PLAN §4.4 & §7.2).
 * Avoids deprecated EncryptedSharedPreferences while keeping zero third-party SDK overhead.
 */
class AndroidKeystoreAeadCipher(
    private val alias: String = "verse_master_key",
) : AeadCipher {
    private fun secretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_TYPE).apply { load(null) }
        val existing = ks.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_TYPE).run {
            init(spec)
            generateKey()
        }
    }

    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        if (associatedData.isNotEmpty()) cipher.updateAAD(associatedData)
        val iv = cipher.iv
        val sealed = cipher.doFinal(plaintext)
        return ByteArray(1 + iv.size + sealed.size).apply {
            this[0] = iv.size.toByte()
            iv.copyInto(this, 1)
            sealed.copyInto(this, 1 + iv.size)
        }
    }

    override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
        require(ciphertext.size > 13) { "Ciphertext too short" }
        val ivLen = ciphertext[0].toInt() and 0xFF
        require(ivLen in 12..16 && ciphertext.size > 1 + ivLen) { "Invalid IV length" }
        val iv = ciphertext.copyOfRange(1, 1 + ivLen)
        val body = ciphertext.copyOfRange(1 + ivLen, ciphertext.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        if (associatedData.isNotEmpty()) cipher.updateAAD(associatedData)
        return cipher.doFinal(body)
    }

    companion object {
        private const val KEYSTORE_TYPE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }
}

/** Portable in-memory AES-256-GCM cipher for JVM unit tests (same wire format as AndroidKeystoreAeadCipher). */
internal class LocalAesGcmCipher(private val key: SecretKey) : AeadCipher {
    private val rng = SecureRandom()

    override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray {
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        if (associatedData.isNotEmpty()) cipher.updateAAD(associatedData)
        val sealed = cipher.doFinal(plaintext)
        return ByteArray(1 + iv.size + sealed.size).apply {
            this[0] = iv.size.toByte()
            iv.copyInto(this, 1)
            sealed.copyInto(this, 1 + iv.size)
        }
    }

    override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray {
        require(ciphertext.size > 13) { "Ciphertext too short" }
        val ivLen = ciphertext[0].toInt() and 0xFF
        require(ivLen in 12..16 && ciphertext.size > 1 + ivLen) { "Invalid IV length" }
        val iv = ciphertext.copyOfRange(1, 1 + ivLen)
        val body = ciphertext.copyOfRange(1 + ivLen, ciphertext.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        if (associatedData.isNotEmpty()) cipher.updateAAD(associatedData)
        return cipher.doFinal(body)
    }
}

/**
 * Encrypted credential vault storing only AES-256-GCM ciphertext per key on disk.
 * Never persists plaintext API keys or WebDAV passwords.
 */
class SecureCredentialStore(
    private val vaultFile: File,
    private val cipher: AeadCipher,
) {
    constructor(context: Context) : this(
        vaultFile = File(context.filesDir, "secure_vault.enc"),
        cipher = AndroidKeystoreAeadCipher(),
    )

    private val lock = Any()
    private val configuredState = MutableStateFlow<Set<String>>(emptySet())
    val configuredKeys: StateFlow<Set<String>> = configuredState.asStateFlow()

    init {
        synchronized(lock) {
            configuredState.value = readEntriesLocked().keys.toSet()
        }
    }

    fun get(key: String): String? = synchronized(lock) {
        val encoded = readEntriesLocked()[key] ?: return null
        return runCatching {
            val raw = Base64.getDecoder().decode(encoded)
            cipher.decrypt(raw, key.encodeToByteArray()).decodeToString()
        }.getOrNull()
    }

    fun put(key: String, value: String?) = synchronized(lock) {
        // An unreadable vault must not become an empty vault on the next save.
        val entries = readEntriesLocked(forWrite = true).toMutableMap()
        // One slot per service. Only explicit save/clear replaces an earlier binding.
        val slot = key.substringBefore('@')
        entries.keys.removeAll { it.substringBefore('@') == slot }
        val secret = if (slot == CredentialKey.WEBDAV_PASSWORD) value else value?.trim()
        if (!secret.isNullOrBlank()) {
            val encrypted = cipher.encrypt(secret.encodeToByteArray(), key.encodeToByteArray())
            entries[key] = Base64.getEncoder().encodeToString(encrypted)
        }
        writeEntriesLocked(entries)
        configuredState.value = entries.keys.toSet()
    }

    fun clearAll() = synchronized(lock) {
        if (vaultFile.exists()) check(vaultFile.delete())
        configuredState.value = emptySet()
    }

    fun isConfigured(key: String): Boolean = key in configuredState.value

    private fun readEntriesLocked(forWrite: Boolean = false): Map<String, String> {
        if (!vaultFile.isFile) return emptyMap()
        return try {
            val obj = Json.parseToJsonElement(vaultFile.readText(Charsets.UTF_8)).jsonObject
            obj.mapValues { it.value.jsonPrimitive.content }
        } catch (e: Exception) {
            if (forWrite) throw e
            emptyMap()
        }
    }

    private fun writeEntriesLocked(entries: Map<String, String>) {
        vaultFile.parentFile?.mkdirs()
        val payload: JsonObject = buildJsonObject {
            for ((k, v) in entries) put(k, JsonPrimitive(v))
        }
        val tmp = File(vaultFile.parentFile, "${vaultFile.name}.tmp")
        try {
            tmp.writeText(payload.toString(), Charsets.UTF_8)
            check(tmp.renameTo(vaultFile))
        } finally {
            tmp.delete()
        }
    }

    companion object {
        private val SENSITIVE_HEADERS = setOf(
            "authorization",
            "ocp-apim-subscription-key",
            "api-key",
            "x-api-key",
            "x-goog-api-key",
            "deepl-auth-key",
        )

        /** Redacts sensitive HTTP auth headers before any diagnostic formatting. */
        fun redactHeaders(headers: Map<String, String>): Map<String, String> =
            headers.mapValues { (name, value) ->
                if (name.lowercase() in SENSITIVE_HEADERS) "[REDACTED]" else value
            }
    }
}
