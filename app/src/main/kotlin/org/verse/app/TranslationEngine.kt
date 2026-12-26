package org.verse.app

import java.io.BufferedReader
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.verse.library.pack.PackPoem

enum class TranslationProviderId(val wireId: String) {
    OPENAI("openai"),
    AZURE("azure"),
    GOOGLE("google"),
    DEEPL("deepl"),
    YOUDAO("youdao"),
    LIBRETRANSLATE("libretranslate"),
}

enum class PromptStyle(val wireId: String) {
    LITERAL("literal"),
    POETIC("poetic"),
    VERNACULAR("vernacular"),
}

data class TranslationConfig(
    val provider: TranslationProviderId = TranslationProviderId.OPENAI,
    val targetLang: String = "auto", // "auto", "zh-Hans", "en"
    val promptStyle: PromptStyle = PromptStyle.POETIC,
    val openAiBaseUrl: String = "https://api.openai.com/v1",
    val openAiModel: String = "gpt-4o-mini",
    val azureRegion: String = "",
    val youdaoAppKey: String = "",
    val libreEndpoint: String = "",
    val promptLiteral: String = DEFAULT_PROMPT_LITERAL,
    val promptPoetic: String = DEFAULT_PROMPT_POETIC,
    val promptVernacular: String = DEFAULT_PROMPT_VERNACULAR,
) {
    fun promptFor(style: PromptStyle): String = when (style) {
        PromptStyle.LITERAL -> promptLiteral.ifBlank { DEFAULT_PROMPT_LITERAL }
        PromptStyle.POETIC -> promptPoetic.ifBlank { DEFAULT_PROMPT_POETIC }
        PromptStyle.VERNACULAR -> promptVernacular.ifBlank { DEFAULT_PROMPT_VERNACULAR }
    }

    companion object {
        const val DEFAULT_PROMPT_LITERAL =
            "You are a scholarly poetry translator. Translate the poem faithfully line by line, preserving imagery, line breaks, and stanza blanks. Output ONLY the translated title on the first line (prefixed with 'TITLE: '), followed by a blank line, then the translated lines without commentary."
        const val DEFAULT_PROMPT_POETIC =
            "You are a literary poet-translator. Render the poem with natural rhythm, cadence, and tonal grace while remaining faithful to its meaning and stanza structure. Output ONLY the translated title on the first line (prefixed with 'TITLE: '), followed by a blank line, then the translated lines."
        const val DEFAULT_PROMPT_VERNACULAR =
            "You are a clear modern literary annotator. Translate the poem into accessible, vivid contemporary prose-verse preserving each stanza's flow so modern readers grasp every image immediately. Output ONLY the translated title on the first line (prefixed with 'TITLE: '), followed by a blank line, then the rendered lines."
    }
}

data class TranslationOutput(
    val targetLang: String,
    val provider: String,
    val style: String,
    val model: String,
    val credit: String,
    val translatedTitle: String?,
    val translatedLines: List<String>,
)

data class OfflineNoteMatch(val note: String)

class TranslationException(message: String) : IOException(message)

/**
 * Direct BYOK multi-engine & OpenAI-compatible SSE translation and contextual
 * word explanation engine (PLAN §2.2 Modules 5 & 6).
 * Strictly user-triggered; never connects to any developer relay server.
 */
object TranslationEngine {
    private val json = Json { ignoreUnknownKeys = true }

    fun resolveTargetLang(poemLang: String, preferred: String, uiLocale: String): String {
        if (preferred == "zh-Hans" || preferred == "en") return preferred
        val language = poemLang.substringBefore('-')
        return when {
            language == "zh" -> "en"
            language == "en" -> "zh-Hans"
            uiLocale.startsWith("zh", ignoreCase = true) -> "zh-Hans"
            else -> "en"
        }
    }

    fun isConfigured(config: TranslationConfig, creds: SecureCredentialStore): Boolean = when (config.provider) {
        TranslationProviderId.OPENAI -> isAiExplainerConfigured(config, creds)
        TranslationProviderId.LIBRETRANSLATE -> config.libreUrl != null
        else -> config.credential.isSaved(creds.configuredKeys.value)
    }

    fun isAiExplainerConfigured(config: TranslationConfig, creds: SecureCredentialStore): Boolean =
        config.openAiModel.isNotBlank() &&
            (config.chatCredential.isSaved(creds.configuredKeys.value) || config.chatUrl?.isLoopback == true)

    /** Offline-first lookup against poem notes (works in airplane mode, handles both phrases and full lines). */
    fun lookupOfflineNotes(poem: PackPoem, selectedText: String): List<OfflineNoteMatch> {
        val needle = selectedText.trim()
        if (needle.isEmpty() || poem.notes.isEmpty()) return emptyList()
        val lowerNeedle = needle.lowercase()
        val tokens = lowerNeedle.split(Regex("[\\s,.;:!?，。；：！？、“”‘’\"'()（）]+"))
            .filter { it.length >= 2 || (it.length == 1 && it[0].code >= 0x4E00) }
        val cjkChars = lowerNeedle.filter { it.code in 0x4E00..0x9FFF }
        val bigrams = if (cjkChars.length >= 2) {
            (0 until cjkChars.length - 1).map { cjkChars.substring(it, it + 2) }.distinct()
        } else emptyList()

        val scored = poem.notes.mapNotNull { note ->
            val lowerNote = note.lowercase()
            val headword = lowerNote.substringBefore('：').substringBefore(':').trim()
            val headwordMatch = headword.isNotEmpty() &&
                (headword.length >= 2 || headword[0].code in 0x4E00..0x9FFF) &&
                headword in lowerNeedle
            var score = 0
            if (lowerNeedle in lowerNote) score += 100
            if (headwordMatch) score += 90
            score += tokens.count { it in lowerNote } * 10
            score += bigrams.count { it in lowerNote } * 8
            if (score > 0) score to OfflineNoteMatch(note) else null
        }.sortedByDescending { it.first }
        return scored.map { it.second }
    }

    suspend fun translatePoem(
        poem: PackPoem,
        targetLang: String,
        style: PromptStyle,
        config: TranslationConfig,
        creds: SecureCredentialStore,
        onDelta: (String) -> Unit = {},
    ): TranslationOutput = withContext(Dispatchers.IO) {
        when (config.provider) {
            TranslationProviderId.OPENAI -> translateOpenAi(poem, targetLang, style, config, creds, onDelta)
            TranslationProviderId.AZURE -> translateAzure(poem, targetLang, config, creds)
            TranslationProviderId.GOOGLE -> translateGoogle(poem, targetLang, creds)
            TranslationProviderId.DEEPL -> translateDeepL(poem, targetLang, creds)
            TranslationProviderId.YOUDAO -> translateYoudao(poem, targetLang, config, creds)
            TranslationProviderId.LIBRETRANSLATE -> translateLibre(poem, targetLang, config, creds)
        }.also {
            if (it.translatedLines.none(String::isNotBlank)) throw TranslationException("Empty translation")
        }
    }

    suspend fun explainSelection(
        poem: PackPoem,
        selectedText: String,
        stanzaContext: String,
        uiLocale: String,
        config: TranslationConfig,
        creds: SecureCredentialStore,
        onDelta: (String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        if (!isAiExplainerConfigured(config, creds)) {
            throw TranslationException("AI provider not configured")
        }
        val apiKey = config.chatCredential.read(creds).orEmpty()
        if (apiKey.isBlank() && !isLocalEndpoint(config.openAiBaseUrl)) throw TranslationException("Missing API Key")
        val answerLang = if (uiLocale.startsWith("zh", ignoreCase = true)) "Simplified Chinese (简体中文)" else "English"
        val systemPrompt = buildString {
            append("You are an erudite poetry scholar helping a reader understand a selected phrase in context. ")
            append("Respond in $answerLang with three concise, well-spaced sections:\n")
            if (uiLocale.startsWith("zh", ignoreCase = true)) {
                append("1. 字面本义\n2. 诗中语境与典故修辞\n3. 简要赏析\n")
            } else {
                append("1. Literal Meaning\n2. Contextual Meaning & Allusion\n3. Literary Nuance\n")
            }
            append("Keep the explanation clear, serene, and under 220 words.")
        }
        val userPrompt = buildString {
            appendLine("Poem: ${poem.title}")
            appendLine("Author: ${poem.author}${poem.era?.let { " ($it)" }.orEmpty()}")
            appendLine("Language: ${poem.lang}")
            appendLine("Selected phrase: $selectedText")
            if (stanzaContext.isNotBlank()) {
                appendLine()
                appendLine("Surrounding lines:")
                appendLine(stanzaContext)
            }
        }
        streamOpenAiChat(
            baseUrl = config.openAiBaseUrl,
            apiKey = apiKey,
            model = config.openAiModel.trim(),
            systemPrompt = systemPrompt,
            userPrompt = userPrompt,
            onDelta = onDelta,
        )
    }

    // --- OpenAI-compatible SSE streaming ----------------------------------------------------

    private suspend fun translateOpenAi(
        poem: PackPoem,
        targetLang: String,
        style: PromptStyle,
        config: TranslationConfig,
        creds: SecureCredentialStore,
        onDelta: (String) -> Unit,
    ): TranslationOutput {
        val apiKey = config.chatCredential.read(creds).orEmpty()
        if (apiKey.isBlank() && !isLocalEndpoint(config.openAiBaseUrl)) {
            throw TranslationException("Missing API Key")
        }
        val targetLabel = if (targetLang.startsWith("zh")) "Simplified Chinese (简体中文)" else "English"
        val userPrompt = buildString {
            appendLine("Translate the following poem into $targetLabel.")
            appendLine("Original title: ${poem.title}")
            appendLine("Author: ${poem.author}${poem.era?.let { " ($it)" }.orEmpty()}")
            appendLine()
            poem.lines.forEach { appendLine(it) }
        }
        val fullText = streamOpenAiChat(
            baseUrl = config.openAiBaseUrl,
            apiKey = apiKey,
            model = config.openAiModel.trim(),
            systemPrompt = config.promptFor(style),
            userPrompt = userPrompt,
            onDelta = onDelta,
        )
        val (title, lines) = parseTranslatedPoemText(fullText, emptyList())
        val credit = "AI · ${config.openAiModel} (${style.wireId})"
        return TranslationOutput(
            targetLang = targetLang,
            provider = TranslationProviderId.OPENAI.wireId,
            style = style.wireId,
            model = config.openAiModel.trim(),
            credit = credit,
            translatedTitle = title,
            translatedLines = lines,
        )
    }

    private suspend fun streamOpenAiChat(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        onDelta: (String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val endpoint = normalizeChatUrl(baseUrl)
        val payload = buildJsonObject {
            put("model", JsonPrimitive(model.trim()))
            put("stream", JsonPrimitive(true))
            put("temperature", JsonPrimitive(0.4))
            put(
                "messages",
                buildJsonArray {
                    add(buildJsonObject {
                        put("role", JsonPrimitive("system"))
                        put("content", JsonPrimitive(systemPrompt))
                    })
                    add(buildJsonObject {
                        put("role", JsonPrimitive("user"))
                        put("content", JsonPrimitive(userPrompt))
                    })
                },
            )
        }.toString()

        val headers = if (apiKey.isBlank()) emptyMap() else mapOf("Authorization" to "Bearer $apiKey")
        TranslationHttp.post(endpoint, payload, headers) { reader, events ->
            val text = if (events) {
                readEvents(reader, onDelta)
            } else {
                // Some compatible endpoints ignore stream=true or omit the SSE content type.
                val body = reader.readText().trim()
                if (body.startsWith("{")) {
                    val choice = chatChoice(body) ?: throw TranslationException("Missing chat choice")
                    choice["message"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull.orEmpty()
                } else body.reader().buffered().use { readEvents(it, onDelta) }
            }.trim()
            if (text.isEmpty()) throw TranslationException("Empty response from AI provider")
            onDelta(text)
            text
        }
    }

    private fun readEvents(reader: BufferedReader, onDelta: (String) -> Unit): String {
        val text = StringBuilder()
        var lastUpdate = 0L
        while (true) {
            val line = reader.readLine()?.trim() ?: throw TranslationException("Incomplete chat stream")
            if (!line.startsWith("data:")) continue
            val payload = line.removePrefix("data:").trim()
            if (payload == "[DONE]") break
            if (payload.isEmpty()) continue
            val choice = chatChoice(payload) ?: continue
            val delta = chatContent(choice)
            if (!delta.isNullOrEmpty()) {
                text.append(delta)
                // Avoid copying an entire long poem on every individual token.
                val now = System.nanoTime()
                if (lastUpdate == 0L || now - lastUpdate > 50_000_000L) {
                    onDelta(text.toString())
                    lastUpdate = now
                }
            }
            if (choice["finish_reason"]?.jsonPrimitive?.contentOrNull == "stop") break
        }
        return text.toString()
    }

    // --- Traditional BYOK engines -----------------------------------------------------------

    private suspend fun translateAzure(
        poem: PackPoem,
        targetLang: String,
        config: TranslationConfig,
        creds: SecureCredentialStore,
    ): TranslationOutput {
        val key = creds.get(CredentialKey.AZURE_API_KEY).orEmpty()
        if (key.isBlank()) throw TranslationException("Missing Azure API Key")
        val to = if (targetLang.startsWith("zh")) "zh-Hans" else "en"
        val url = "https://api.cognitive.microsofttranslator.com/translate?api-version=3.0&to=$to"
        val bodyText = poem.title + "\n\n" + poem.lines.joinToString("\n")
        val payload = buildJsonArray {
            add(buildJsonObject { put("Text", JsonPrimitive(bodyText)) })
        }.toString()
        val headers = buildMap {
            put("Ocp-Apim-Subscription-Key", key)
            if (config.azureRegion.isNotBlank()) put("Ocp-Apim-Subscription-Region", config.azureRegion.trim())
        }
        val resp = TranslationHttp.post(url, payload, headers)
        val translated = json.parseToJsonElement(resp).jsonArray.firstOrNull()
            ?.jsonObject?.get("translations")?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            ?: throw TranslationException("Unexpected Azure response")
        val (title, lines) = splitTitleAndBody(translated, poem.lines)
        return TranslationOutput(
            targetLang = targetLang,
            provider = TranslationProviderId.AZURE.wireId,
            style = "default",
            model = "",
            credit = "Azure AI Translator",
            translatedTitle = title,
            translatedLines = lines,
        )
    }

    private suspend fun translateGoogle(
        poem: PackPoem,
        targetLang: String,
        creds: SecureCredentialStore,
    ): TranslationOutput {
        val key = creds.get(CredentialKey.GOOGLE_API_KEY).orEmpty()
        if (key.isBlank()) throw TranslationException("Missing Google Cloud API Key")
        val to = if (targetLang.startsWith("zh")) "zh-CN" else "en"
        val url = "https://translation.googleapis.com/language/translate/v2"
        val bodyText = poem.title + "\n\n" + poem.lines.joinToString("\n")
        val payload = buildJsonObject {
            put("q", JsonPrimitive(bodyText))
            put("target", JsonPrimitive(to))
            put("format", JsonPrimitive("text"))
        }.toString()
        val resp = TranslationHttp.post(url, payload, mapOf("X-Goog-Api-Key" to key))
        val translated = json.parseToJsonElement(resp).jsonObject["data"]?.jsonObject
            ?.get("translations")?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("translatedText")?.jsonPrimitive?.contentOrNull
            ?: throw TranslationException("Unexpected Google Translate response")
        val (title, lines) = splitTitleAndBody(translated, poem.lines)
        return TranslationOutput(
            targetLang = targetLang,
            provider = TranslationProviderId.GOOGLE.wireId,
            style = "default",
            model = "",
            credit = "Google Cloud Translation",
            translatedTitle = title,
            translatedLines = lines,
        )
    }

    private suspend fun translateDeepL(
        poem: PackPoem,
        targetLang: String,
        creds: SecureCredentialStore,
    ): TranslationOutput {
        val key = creds.get(CredentialKey.DEEPL_API_KEY).orEmpty()
        if (key.isBlank()) throw TranslationException("Missing DeepL Auth Key")
        val host = if (key.endsWith(":fx")) "https://api-free.deepl.com" else "https://api.deepl.com"
        val to = if (targetLang.startsWith("zh")) "ZH" else "EN"
        val bodyText = poem.title + "\n\n" + poem.lines.joinToString("\n")
        val payload = buildJsonObject {
            put("text", buildJsonArray { add(JsonPrimitive(bodyText)) })
            put("target_lang", JsonPrimitive(to))
        }.toString()
        val resp = TranslationHttp.post(
            "$host/v2/translate",
            payload,
            mapOf("Authorization" to "DeepL-Auth-Key $key"),
        )
        val translated = json.parseToJsonElement(resp).jsonObject["translations"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            ?: throw TranslationException("Unexpected DeepL response")
        val (title, lines) = splitTitleAndBody(translated, poem.lines)
        return TranslationOutput(
            targetLang = targetLang,
            provider = TranslationProviderId.DEEPL.wireId,
            style = "default",
            model = "",
            credit = "DeepL API",
            translatedTitle = title,
            translatedLines = lines,
        )
    }

    private suspend fun translateYoudao(
        poem: PackPoem,
        targetLang: String,
        config: TranslationConfig,
        creds: SecureCredentialStore,
    ): TranslationOutput {
        val appKey = config.youdaoAppKey.trim()
        val appSecret = config.credential.read(creds).orEmpty()
        if (appKey.isBlank() || appSecret.isBlank()) throw TranslationException("Missing Youdao credentials")
        val to = if (targetLang.startsWith("zh")) "zh-CHS" else "en"
        val q = poem.title + "\n\n" + poem.lines.joinToString("\n")
        val salt = UUID.randomUUID().toString()
        val curtime = (System.currentTimeMillis() / 1000L).toString()
        val sign = youdaoSign(appKey, q, salt, curtime, appSecret)
        val form = listOf(
            "q" to q,
            "from" to "auto",
            "to" to to,
            "appKey" to appKey,
            "salt" to salt,
            "sign" to sign,
            "signType" to "v3",
            "curtime" to curtime,
        ).joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }

        val resp = TranslationHttp.post(YOUDAO_URL, form, form = true)
        val root = json.parseToJsonElement(resp).jsonObject
        val errCode = root["errorCode"]?.jsonPrimitive?.contentOrNull
        if (errCode != "0") throw TranslationException("Youdao error $errCode")
        val translated = root["translation"]?.jsonArray?.joinToString("\n") { it.jsonPrimitive.content }
            ?: throw TranslationException("Unexpected Youdao response")
        val (title, lines) = splitTitleAndBody(translated, poem.lines)
        return TranslationOutput(
            targetLang = targetLang,
            provider = TranslationProviderId.YOUDAO.wireId,
            style = "default",
            model = "",
            credit = "有道智云",
            translatedTitle = title,
            translatedLines = lines,
        )
    }

    private suspend fun translateLibre(
        poem: PackPoem,
        targetLang: String,
        config: TranslationConfig,
        creds: SecureCredentialStore,
    ): TranslationOutput {
        val url = config.libreUrl?.toString() ?: throw TranslationException("Invalid LibreTranslate endpoint")
        val to = if (targetLang.startsWith("zh")) "zh" else "en"
        val key = config.credential.read(creds).orEmpty()
        val bodyText = poem.title + "\n\n" + poem.lines.joinToString("\n")
        val payload = buildJsonObject {
            put("q", JsonPrimitive(bodyText))
            put("source", JsonPrimitive("auto"))
            put("target", JsonPrimitive(to))
            put("format", JsonPrimitive("text"))
            if (key.isNotBlank()) put("api_key", JsonPrimitive(key))
        }.toString()
        val resp = TranslationHttp.post(url, payload)
        val translated = json.parseToJsonElement(resp).jsonObject["translatedText"]?.jsonPrimitive?.contentOrNull
            ?: throw TranslationException("Unexpected LibreTranslate response")
        val (title, lines) = splitTitleAndBody(translated, poem.lines)
        return TranslationOutput(
            targetLang = targetLang,
            provider = TranslationProviderId.LIBRETRANSLATE.wireId,
            style = "default",
            model = "",
            credit = "LibreTranslate",
            translatedTitle = title,
            translatedLines = lines,
        )
    }

    // --- Parsing & HTTP helpers -------------------------------------------------------------

    internal fun normalizeChatUrl(baseUrl: String): String =
        TranslationConfig(openAiBaseUrl = baseUrl).chatUrl?.toString()
            ?: throw TranslationException("Invalid chat endpoint")

    internal fun isLocalEndpoint(url: String): Boolean = directServiceUrl(url, allowLocal = true)?.isLoopback == true

    private fun chatChoice(payload: String): JsonObject? {
        val root = json.parseToJsonElement(payload).jsonObject
        if ("error" in root) throw TranslationException("Chat provider returned an error")
        val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
        val reason = choice["finish_reason"]?.jsonPrimitive?.contentOrNull
        if (reason != null && reason != "stop") throw TranslationException("Incomplete chat response")
        return choice
    }

    private fun chatContent(choice: JsonObject): String? =
        choice["delta"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            ?: choice["message"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull

    internal fun parseSseDataLine(line: String): String? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("data:")) return null
        val payload = trimmed.removePrefix("data:").trim()
        if (payload.isEmpty() || payload == "[DONE]") return null
        return runCatching { chatChoice(payload)?.let(::chatContent) }.getOrNull()
    }

    internal fun parseTranslatedPoemText(raw: String, fallbackLines: List<String>): Pair<String?, List<String>> {
        val cleaned = raw.replace("\r\n", "\n").replace('\r', '\n').trim()
        val rawLines = cleaned.split('\n')
        val first = rawLines.firstOrNull()?.trim().orEmpty()
        return if (first.startsWith("TITLE:", ignoreCase = true) || first.startsWith("标题：") || first.startsWith("标题:")) {
            val title = first.substringAfter(':').substringAfter('：').trim().takeIf { it.isNotEmpty() }
            val body = rawLines.drop(1).dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
            title to (body.ifEmpty { fallbackLines })
        } else {
            null to rawLines.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }.ifEmpty { fallbackLines }
        }
    }

    private fun splitTitleAndBody(raw: String, fallbackLines: List<String>): Pair<String?, List<String>> {
        val lines = raw.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val title = lines.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        val rest = lines.drop(1).dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
        return if (rest.isNotEmpty()) title to rest else null to (lines.ifEmpty { fallbackLines })
    }

    internal fun youdaoSign(appKey: String, q: String, salt: String, curtime: String, appSecret: String): String {
        val input = if (q.length <= 20) q else q.take(10) + q.length.toString() + q.takeLast(10)
        val raw = appKey + input + salt + curtime + appSecret
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.encodeToByteArray())
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }
}
