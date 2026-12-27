package org.verse.app

import java.security.MessageDigest
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** JSON boundaries keep a model name, a prompt, and an endpoint unambiguous. Never pass secrets. */
internal fun fingerprint(vararg fields: String): String =
    MessageDigest.getInstance("SHA-256").digest(Json.encodeToString(fields.toList()).encodeToByteArray()).toHexString()

internal val HttpUrl.isLoopback: Boolean get() = host == "localhost" || host == "127.0.0.1"

/** Use this parser both to bind the credential and to build the actual request. */
internal fun directHttpUrl(raw: String): HttpUrl? {
    val text = raw.trim()
    if (text.any { it.isISOControl() || it == '\\' } || "://" !in text) return null
    val authority = text.substringAfter("://").substringBefore('/')
    if (authority.isBlank() || '@' in authority) return null
    val url = text.toHttpUrlOrNull() ?: return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.query != null || url.fragment != null) return null
    return url
}

internal fun directServiceUrl(raw: String, allowLocal: Boolean = false): HttpUrl? =
    directHttpUrl(raw)?.takeIf { it.isHttps || (allowLocal && it.isLoopback) }

private fun translationUrl(raw: String, suffix: String): HttpUrl? {
    val base = directServiceUrl(raw, allowLocal = true)?.toString()?.trimEnd('/') ?: return null
    return (if (base.endsWith(suffix)) base else base + suffix).toHttpUrlOrNull()
}

internal val TranslationConfig.chatUrl get() = translationUrl(openAiBaseUrl, "/chat/completions")
internal val TranslationConfig.libreUrl get() = translationUrl(libreEndpoint, "/translate")

/** The scoped name is also the authenticated associated data in the Keystore vault.
 * A legacy unscoped key has no known destination and is never adopted automatically. */
internal data class CredentialBinding(val slot: String, val key: String? = slot) {
    fun isSaved(keys: Set<String>): Boolean = key != null && key in keys
    fun read(store: SecureCredentialStore): String? = key?.let(store::get)
    fun owns(entry: String): Boolean = entry.substringBefore('@') == slot

    companion object {
        fun scoped(slot: String, endpoint: HttpUrl?, account: String = ""): CredentialBinding {
            val key = endpoint?.takeIf { it.isHttps || slot == CredentialKey.WEBDAV_PASSWORD }?.let {
                slot + "@" + fingerprint(it.toString().trimEnd('/'), account)
            }
            return CredentialBinding(slot, key)
        }
    }
}

internal val TranslationConfig.chatCredential: CredentialBinding
    get() = CredentialBinding.scoped(CredentialKey.OPENAI_API_KEY, chatUrl)

internal val TranslationConfig.credential: CredentialBinding
    get() = when (provider) {
        TranslationProviderId.OPENAI -> chatCredential
        TranslationProviderId.LIBRETRANSLATE -> CredentialBinding.scoped(CredentialKey.LIBRE_API_KEY, libreUrl)
        TranslationProviderId.YOUDAO -> CredentialBinding.scoped(
            CredentialKey.YOUDAO_APP_SECRET, directServiceUrl(YOUDAO_URL)?.takeIf { youdaoAppKey.isNotBlank() },
            youdaoAppKey.trim(),
        )
        TranslationProviderId.AZURE -> CredentialBinding(CredentialKey.AZURE_API_KEY)
        TranslationProviderId.GOOGLE -> CredentialBinding(CredentialKey.GOOGLE_API_KEY)
        TranslationProviderId.DEEPL -> CredentialBinding(CredentialKey.DEEPL_API_KEY)
    }

internal const val YOUDAO_URL = "https://openapi.youdao.com/api"

internal val WebDavConfig.credential: CredentialBinding
    get() = CredentialBinding.scoped(
        CredentialKey.WEBDAV_PASSWORD,
        directHttpUrl(serverUrl)?.takeIf { username.isNotBlank() && ':' !in username && username.none(Char::isISOControl) },
        username.trim(),
    )
