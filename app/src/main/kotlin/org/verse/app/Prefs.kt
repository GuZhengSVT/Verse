package org.verse.app

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import org.verse.app.ui.AppPalette
import org.verse.app.ui.ReaderThemeId
import org.verse.library.newDailySalt

enum class TextAlignment { AUTO, START, CENTER }

enum class Appearance { SYSTEM, LIGHT, DARK }

enum class TranslationLayout { BELOW, INTERLINEAR, HIDDEN }

/** Reading canvas settings (Apple Books "Themes & Settings"). Indices refer to the step tables below. */
data class ReaderPrefs(
    val theme: ReaderThemeId = ReaderThemeId.ORIGINAL,
    val sizeSp: Int = 19,
    val weight: Int = 0, // zero follows the reading theme
    val alignment: TextAlignment = TextAlignment.AUTO,
    val lineSpacing: Int = 1,
    val letterSpacing: Int = 0,
    val margin: Int = 1,
    val lineGuide: Boolean = false,
    val translation: TranslationLayout = TranslationLayout.BELOW,
) {
    companion object {
        val SIZES = 12..44
        val WEIGHTS = listOf(0, 400, 500, 700)
        fun legacySize(step: Int) = listOf(15, 17, 19, 21, 24, 27, 30, 34).getOrNull(step) ?: 19
        val LINE_HEIGHTS = floatArrayOf(1.55f, 1.85f, 2.1f)
        val LETTER_SPACING = floatArrayOf(0f, 0.04f, 0.1f)
        val MARGINS = intArrayOf(20, 32, 48)
    }
}

data class LastRead(
    val id: Long,
    val title: String,
    val author: String,
    val packId: String,
    val canonicalKey: String,
    // 0 is the heading, 1..N are original lines including stanza breaks.
    val line: Int = 0,
)

data class Prefs(
    val palette: AppPalette = AppPalette.CINNABAR,
    val appearance: Appearance = Appearance.SYSTEM,
    val inkDisplay: Boolean = false,
    val reduceTransparency: Boolean = false,
    val reader: ReaderPrefs = ReaderPrefs(),
    val zhFont: String? = null,
    val enFont: String? = null,
    val history: List<String> = emptyList(),
    val lastRead: LastRead? = null,
    val translation: TranslationConfig = TranslationConfig(),
    val webDav: WebDavConfig = WebDavConfig(),
)

/**
 * Small, synchronous settings store. SharedPreferences lets the first frame use the saved theme
 * without a flash. API keys and WebDAV passwords belong in SecureCredentialStore.
 */
class PrefStore(context: Context) {
    private val sp = context.getSharedPreferences("verse_prefs", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val prefs: StateFlow<Prefs> = state.asStateFlow()

    fun update(transform: (Prefs) -> Prefs) {
        val next = state.updateAndGet(transform)
        save(next)
    }

    fun saveReadingLine(id: Long, line: Int) {
        val prefs = state.value
        val last = prefs.lastRead ?: return
        if (last.id != id || last.line == line) return
        state.value = prefs.copy(lastRead = last.copy(line = line))
        sp.edit { putInt("last.line", line) }
    }

    /** Persisted per install so the poem of the day is stable through the day and across restarts. */
    val dailySalt: ByteArray by lazy {
        sp.getString(SALT, null)?.let { Base64.decode(it, Base64.NO_WRAP) }?.takeIf { it.isNotEmpty() }
            ?: newDailySalt().also { sp.edit { putString(SALT, Base64.encodeToString(it, Base64.NO_WRAP)) } }
    }

    private fun load(): Prefs {
        val reader = ReaderPrefs(
            theme = enumOr(sp.getString("reader.theme", null), ReaderThemeId.ORIGINAL),
            sizeSp = sp.getInt("reader.size", ReaderPrefs.legacySize(sp.getInt("reader.font", 2))).coerceIn(ReaderPrefs.SIZES),
            weight = sp.getInt("reader.weight", 0).takeIf { it in ReaderPrefs.WEIGHTS } ?: 0,
            alignment = enumOr(sp.getString("reader.align", null), TextAlignment.AUTO),
            lineSpacing = sp.getInt("reader.line", 1).coerceIn(ReaderPrefs.LINE_HEIGHTS.indices),
            letterSpacing = sp.getInt("reader.letter", 0).coerceIn(ReaderPrefs.LETTER_SPACING.indices),
            margin = sp.getInt("reader.margin", 1).coerceIn(ReaderPrefs.MARGINS.indices),
            lineGuide = sp.getBoolean("reader.guide", false),
            translation = enumOr(sp.getString("reader.translation", null), TranslationLayout.BELOW),
        )
        val packId = sp.getString("last.pack", null)?.takeIf { it.isNotBlank() }
        val canonicalKey = sp.getString("last.key", null)?.takeIf { it.isNotBlank() }
        val last = if (sp.contains("last.id") && packId != null && canonicalKey != null) {
            LastRead(
                sp.getLong("last.id", 0), sp.getString("last.title", "").orEmpty(), sp.getString("last.author", "").orEmpty(),
                packId, canonicalKey, sp.getInt("last.line", 0).coerceAtLeast(0),
            )
        } else null
        val translation = TranslationConfig(
            provider = enumOr(sp.getString("trans.provider", null), TranslationProviderId.OPENAI),
            targetLang = sp.getString("trans.target", "auto").orEmpty().ifBlank { "auto" },
            promptStyle = enumOr(sp.getString("trans.style", null), PromptStyle.POETIC),
            openAiBaseUrl = sp.getString("trans.openai.url", TranslationConfig().openAiBaseUrl).orEmpty(),
            openAiModel = sp.getString("trans.openai.model", TranslationConfig().openAiModel).orEmpty(),
            azureRegion = sp.getString("trans.azure.region", "").orEmpty(),
            youdaoAppKey = sp.getString("trans.youdao.appkey", "").orEmpty(),
            libreEndpoint = sp.getString("trans.libre.url", "").orEmpty(),
            promptLiteral = sp.getString("trans.prompt.literal", TranslationConfig.DEFAULT_PROMPT_LITERAL).orEmpty(),
            promptPoetic = sp.getString("trans.prompt.poetic", TranslationConfig.DEFAULT_PROMPT_POETIC).orEmpty(),
            promptVernacular = sp.getString("trans.prompt.vernacular", TranslationConfig.DEFAULT_PROMPT_VERNACULAR).orEmpty(),
        )
        val webDav = WebDavConfig(
            serverUrl = sp.getString("webdav.url", "").orEmpty(),
            username = sp.getString("webdav.user", "").orEmpty(),
            remotePath = sp.getString("webdav.path", "/VerseApp/backups").orEmpty().ifBlank { "/VerseApp/backups" },
            lastSyncedAt = sp.getLong("webdav.last_sync", 0L),
        )
        return Prefs(
            palette = enumOr(sp.getString("palette", null), AppPalette.CINNABAR),
            appearance = enumOr(sp.getString("appearance", null), Appearance.SYSTEM),
            inkDisplay = sp.getBoolean("ink_display", false),
            reduceTransparency = sp.getBoolean("reduce_transparency", false),
            reader = reader,
            zhFont = externalFontName(sp.getString("font.zh", null)),
            enFont = externalFontName(sp.getString("font.en", null)),
            history = sp.getString("history", null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty(),
            lastRead = last,
            translation = translation,
            webDav = webDav,
        )
    }

    private fun save(p: Prefs) {
        sp.edit {
            putString("palette", p.palette.name)
            putString("appearance", p.appearance.name)
            putBoolean("reduce_transparency", p.reduceTransparency)
            putString("reader.theme", p.reader.theme.name)
            putBoolean("ink_display", p.inkDisplay)
            putInt("reader.size", p.reader.sizeSp)
            putInt("reader.weight", p.reader.weight)
            putString("reader.align", p.reader.alignment.name)
            putInt("reader.line", p.reader.lineSpacing)
            putInt("reader.letter", p.reader.letterSpacing)
            putInt("reader.margin", p.reader.margin)
            putBoolean("reader.guide", p.reader.lineGuide)
            putString("reader.translation", p.reader.translation.name)
            putString("font.zh", p.zhFont)
            putString("font.en", p.enFont)
            putString("history", p.history.joinToString("\n"))
            putString("trans.provider", p.translation.provider.name)
            putString("trans.target", p.translation.targetLang)
            putString("trans.style", p.translation.promptStyle.name)
            // Keep incomplete edits in memory. Never persist inline auth or query strings.
            putString("trans.openai.url", directServiceUrl(p.translation.openAiBaseUrl, allowLocal = true)?.toString().orEmpty())
            putString("trans.openai.model", p.translation.openAiModel)
            putString("trans.azure.region", p.translation.azureRegion)
            putString("trans.youdao.appkey", p.translation.youdaoAppKey)
            putString("trans.libre.url", directServiceUrl(p.translation.libreEndpoint, allowLocal = true)?.toString().orEmpty())
            putString("trans.prompt.literal", p.translation.promptLiteral)
            putString("trans.prompt.poetic", p.translation.promptPoetic)
            putString("trans.prompt.vernacular", p.translation.promptVernacular)
            putString("webdav.url", directServiceUrl(p.webDav.serverUrl)?.toString().orEmpty())
            putString("webdav.user", p.webDav.username)
            putString("webdav.path", p.webDav.remotePath)
            putLong("webdav.last_sync", p.webDav.lastSyncedAt)
            val last = p.lastRead
            if (last == null) {
                remove("last.id"); remove("last.title"); remove("last.author")
                remove("last.pack"); remove("last.key"); remove("last.line")
            } else {
                putLong("last.id", last.id); putString("last.title", last.title); putString("last.author", last.author)
                putString("last.pack", last.packId); putString("last.key", last.canonicalKey); putInt("last.line", last.line)
            }
        }
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default

    private companion object {
        const val SALT = "daily_salt"
    }
}
