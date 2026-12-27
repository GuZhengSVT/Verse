package org.verse.app.ui

import androidx.compose.ui.graphics.Color
import java.io.File
import java.nio.file.Files
import javax.crypto.KeyGenerator
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.verse.app.CredentialKey
import org.verse.app.LocalAesGcmCipher
import org.verse.app.PromptStyle
import org.verse.app.SecureCredentialStore
import org.verse.app.TranslationConfig
import org.verse.app.TranslationEngine
import org.verse.app.WebDavConfig
import org.verse.app.WebDavSync
import org.verse.app.credential
import org.verse.app.compactCouplet
import org.verse.app.chatCredential
import org.verse.app.cleanStaleImportSandbox
import org.verse.app.directServiceUrl
import org.verse.app.translationHash
import org.verse.app.translationSourceHash
import org.verse.library.pack.PackPoem

class FrontendUnitTest {
    @Test
    fun inkModeIsOptInAndPreservesContrast() {
        assertFalse(org.verse.app.Prefs().inkDisplay)
        assertEquals(2, inkThemes.size)
        assertEquals(Color.Black, InkColors.label)
        assertEquals(Color.White, InkColors.background)
        assertTrue(contrast(InkColors.tertiaryLabel, InkColors.surface) >= 7)
        for (theme in inkThemes) {
            val colors = theme.inkPalette()
            assertEquals(Color.Black, colors.text)
            assertEquals(Color.White, colors.background)
            assertTrue(contrast(colors.text, colors.highlight) >= 7)
        }
        assertNotEquals(inkThemes.first().inkPalette().weight, inkThemes.last().inkPalette().weight)
    }

    @Test
    fun readingTypeAndLegacyFonts() {
        val prefs = org.verse.app.ReaderPrefs(sizeSp = 24, weight = 700)
        val style = VerseTypography.verseStyle("en", prefs, ReaderThemeId.ORIGINAL.inkPalette(),
            androidx.compose.ui.text.font.FontFamily.Serif)
        assertEquals(24f, style.fontSize.value)
        assertEquals(700, style.fontWeight?.weight)
        assertEquals(19, org.verse.app.ReaderPrefs.legacySize(2))
        assertEquals("思源宋体 CN.otf", org.verse.app.externalFontName("builtin:song"))
        assertEquals("Other.ttf", org.verse.app.externalFontName("Other.ttf"))
    }

    @Test
    fun identifiesWeightAxisWithoutRequiringBundledFonts() {
        val file = File.createTempFile("font-axis", ".ttf")
        try {
            val data = java.nio.ByteBuffer.allocate(64)
            data.putShort(4, 1).putInt(12, 0x66766172).putInt(20, 28)
            data.putShort(32, 16).putShort(36, 1).putShort(38, 20)
            data.putInt(44, 0x77676874)
            file.writeBytes(data.array())
            assertTrue(file.hasWeightAxis())
            file.writeBytes(data.putInt(44, 0x6f70737a).array())
            assertFalse(file.hasWeightAxis())
            file.writeBytes(byteArrayOf(0, 1))
            assertFalse(file.hasWeightAxis())
        } finally {
            file.delete()
        }
    }

    @Test
    fun poemFontScopeKeepsMetadataSeparate() {
        val family = androidx.compose.ui.text.font.FontFamily.Cursive
        val credit = poemCredit("唐 · 王之涣", family, "五言诗")
        assertEquals("唐 · 王之涣 · 五言诗", credit.text)
        assertEquals(family, credit.spanStyles.single().item.fontFamily)
        assertEquals("唐 · 王之涣".length, credit.spanStyles.single().end)
        assertEquals("en", VerseTypography.savedLanguage("en", "汉字", "Author"))
        assertEquals("zh", VerseTypography.savedLanguage(null, "行宫", "元稹"))
        assertEquals("ja", VerseTypography.savedLanguage(null, "雪の夜", "作者"))
        assertEquals("霞鹜文楷轻便版.ttf", org.verse.app.fallbackNames("马善政毛笔楷书.ttf").first())
        assertTrue(org.verse.app.fallbackNames(null).isEmpty())
    }

    private fun relativeLuminance(c: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun contrast(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val bright = maxOf(l1, l2)
        val dark = minOf(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    @Test
    fun appChromeMeetsWcagContrast() {
        for (scheme in AppPalette.entries.flatMap { listOf(it.light, it.night) }) {
            assertTrue(contrast(scheme.label, scheme.background) >= 7.0, "label on bg (${scheme.dark})")
            assertTrue(contrast(scheme.label, scheme.surface) >= 7.0, "label on surface (${scheme.dark})")
            assertTrue(contrast(scheme.secondaryLabel, scheme.surface) >= 4.5, "secondary on surface (${scheme.dark})")
            assertTrue(contrast(scheme.secondaryLabel, scheme.background) >= 4.5, "secondary on bg (${scheme.dark})")
            assertTrue(contrast(scheme.ink, scheme.paper) >= 7.0, "ink on paper (${scheme.dark})")
            assertTrue(contrast(scheme.onAccent, scheme.accent) >= 4.5, "onAccent on accent (${scheme.dark})")
            assertTrue(contrast(scheme.accent, scheme.surface) >= 4.5, "accent on surface (${scheme.dark})")
        }
    }

    @Test
    fun allReaderThemesMeetContrastInLightAndDark() {
        for (theme in ReaderThemeId.entries) {
            for (dark in listOf(false, true)) {
                val p = theme.palette(dark)
                val bodyRatio = contrast(p.text, p.background)
                val secondaryRatio = contrast(p.secondary, p.background)
                val accentRatio = contrast(p.accent, p.background)
                assertTrue(
                    bodyRatio >= 7.0,
                    "${theme.name} (dark=$dark) body contrast $bodyRatio < 7.0",
                )
                assertTrue(
                    secondaryRatio >= 4.5,
                    "${theme.name} (dark=$dark) secondary contrast $secondaryRatio < 4.5",
                )
                assertTrue(
                    accentRatio >= 4.5,
                    "${theme.name} (dark=$dark) accent contrast $accentRatio < 4.5",
                )
            }
        }
    }

    @Test
    fun smallWidgetBreaksCoupletsButKeepsOtherPoemLines() {
        assertEquals("空山新雨后，\n天气晚来秋。", compactCouplet("空山新雨后，天气晚来秋。\n明月松间照，清泉石上流。"))
        assertEquals("两个黄鹂鸣翠柳，\n一行白鹭上青天。", compactCouplet("两个黄鹂鸣翠柳，一行白鹭上青天。"))
        val modern = "灯下，忽然想起你。\n雨停了。"
        assertEquals(modern, compactCouplet(modern))
    }

    @Test
    fun hitLineLocatorFindsChineseAndEnglishStems() {
        val zhLines = listOf("岸灯一盏，松开缆绳。", "明月先随空桨行。", "", "  风把小桥吹作两半，")
        assertEquals(setOf(1), VerseTypography.findHitLines(zhLines, "明月"))
        assertEquals(setOf(1), VerseTypography.findHitLines(zhLines, "月"))

        val enLines = listOf(
            "A moth wandered through the paper timetable.",
            "Every train had left",
            "",
            "  except the one it made",
        )
        assertEquals(setOf(0), VerseTypography.findHitLines(enLines, "wandering"))
        assertEquals(setOf(0), VerseTypography.findHitLines(enLines, "TIMETABLE"))
        assertEquals(emptySet(), VerseTypography.findHitLines(enLines, "   "))
    }

    @Test
    fun shortChineseCenteringRespectsIndentationAndLanguage() {
        val quatrain = listOf("床前明月光，", "疑是地上霜。", "举头望明月，", "低头思故乡。")
        assertTrue(VerseTypography.shouldCenter("zh-Hans", quatrain))

        val indentedModern = listOf("岸灯一盏，松开缆绳。", "明月先随空桨行。", "", "  风把小桥吹作两半，")
        assertFalse(VerseTypography.shouldCenter("zh-Hans", indentedModern))

        val english = listOf("Shall I compare thee", "to a summer's day?")
        assertFalse(VerseTypography.shouldCenter("en", english))
    }

    @Test
    fun shareCardTemplatesAndAnthologyCoversMeetWcagContrast() {
        for (tpl in CardTemplate.entries) {
            val p = tpl.palette
            assertTrue(contrast(p.text, p.background) >= 7.0, "${tpl.name} text contrast < 7.0")
            assertTrue(contrast(p.secondary, p.background) >= 4.5, "${tpl.name} secondary contrast < 4.5")
            assertTrue(contrast(p.accent, p.background) >= 4.5, "${tpl.name} accent contrast < 4.5")
        }
        for (cover in AnthologyCover.entries) {
            assertTrue(contrast(cover.text, cover.background) >= 7.0, "${cover.name} cover text contrast < 7.0")
            assertTrue(contrast(cover.secondary, cover.background) >= 4.5, "${cover.name} cover secondary contrast < 4.5")
        }
    }

    @Test
    fun verticalCjkPunctuationAndColumnSplittingWork() {
        assertEquals('﹁', VerticalCjkLayout.mapPunctuation('「'))
        assertEquals('﹂', VerticalCjkLayout.mapPunctuation('」'))
        assertEquals('︱', VerticalCjkLayout.mapPunctuation('—'))
        assertEquals('明', VerticalCjkLayout.mapPunctuation('明'))
        assertTrue(VerticalCjkLayout.isCornerMark('，'))
        assertTrue(VerticalCjkLayout.isCornerMark('。'))
        assertFalse(VerticalCjkLayout.isCornerMark('月'))
        assertEquals(
            listOf("床前明月", "光，", "疑是地上", "霜。"),
            VerticalCjkLayout.splitColumns(listOf("床前明月光，", "", "疑是地上霜。"), maxCharsPerCol = 4),
        )
    }

    @Test
    fun secureCredentialStoreEncryptsWithAesGcmRejectsTamperingAndRedactsHeaders() {
        val dir = Files.createTempDirectory("verse-vault-test").toFile()
        try {
            val vaultFile = File(dir, "vault.enc")
            val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            val store = SecureCredentialStore(vaultFile, LocalAesGcmCipher(key))

            val secret = "sk-verse-test-secret-987654321"
            store.put(CredentialKey.OPENAI_API_KEY, secret)
            assertTrue(store.isConfigured(CredentialKey.OPENAI_API_KEY))
            assertEquals(secret, store.get(CredentialKey.OPENAI_API_KEY))

            // Verify zero plaintext leakage on disk
            val rawDisk = vaultFile.readText(Charsets.UTF_8)
            assertFalse(secret in rawDisk, "Secret must never be stored in plaintext")

            // Verify persistence across reopen
            val reopened = SecureCredentialStore(vaultFile, LocalAesGcmCipher(key))
            assertEquals(secret, reopened.get(CredentialKey.OPENAI_API_KEY))

            // Verify tampered ciphertext fails safely to null
            val tampered = rawDisk.replaceFirst(rawDisk.substring(rawDisk.length - 12, rawDisk.length - 8), "AAAA")
            vaultFile.writeText(tampered, Charsets.UTF_8)
            assertNull(reopened.get(CredentialKey.OPENAI_API_KEY))

            reopened.clearAll()
            assertFalse(reopened.isConfigured(CredentialKey.OPENAI_API_KEY))

            val redacted = SecureCredentialStore.redactHeaders(
                mapOf(
                    "Authorization" to "Bearer $secret",
                    "Ocp-Apim-Subscription-Key" to "az-secret",
                    "Content-Type" to "application/json",
                ),
            )
            assertEquals("[REDACTED]", redacted["Authorization"])
            assertEquals("[REDACTED]", redacted["Ocp-Apim-Subscription-Key"])
            assertEquals("application/json", redacted["Content-Type"])
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun translationEngineParsesSseOfflineNotesYoudaoSignAndWebDavPaths() {
        assertEquals(
            "Bright moon",
            TranslationEngine.parseSseDataLine("""data: {"choices":[{"delta":{"content":"Bright moon"}}]}"""),
        )
        assertNull(TranslationEngine.parseSseDataLine("data: [DONE]"))
        assertNull(TranslationEngine.parseSseDataLine(": keep-alive"))

        val (title, lines) = TranslationEngine.parseTranslatedPoemText(
            "TITLE: Quiet Night\n\nMoonlight before my bed,\nLike frost upon the ground.",
            fallbackLines = listOf("fallback"),
        )
        assertEquals("Quiet Night", title)
        assertEquals(listOf("Moonlight before my bed,", "Like frost upon the ground."), lines)

        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            TranslationEngine.normalizeChatUrl("https://api.openai.com/v1/"),
        )
        assertEquals("en", TranslationEngine.resolveTargetLang("zh-Hans", "auto", "zh-Hans"))
        assertEquals("zh-Hans", TranslationEngine.resolveTargetLang("en", "auto", "zh-Hans"))

        val sign = TranslationEngine.youdaoSign("app123", "A long poem text exceeding twenty characters", "salt1", "1700000000", "sec999")
        assertEquals(64, sign.length)
        assertTrue(sign.all { it in '0'..'9' || it in 'a'..'f' })

        val poem = PackPoem(
            canonicalKey = "test:zh:1",
            lang = "zh-Hans",
            title = "无题",
            author = "李商隐",
            lines = listOf("蓬山此去无多路，", "青鸟殷勤为探看。", "", "春蚕到死丝方尽。"),
            notes = listOf("青鸟：神话中为西王母传递消息的使者。", "蓬山：蓬莱仙山。"),
        )
        val matches = TranslationEngine.lookupOfflineNotes(poem, "青鸟殷勤")
        assertEquals(1, matches.size)
        assertTrue("西王母" in matches.first().note)

        val stanza = extractStanzaContext(poem.lines, 1)
        assertEquals("蓬山此去无多路，\n青鸟殷勤为探看。", stanza)

        assertEquals(
            "https://dav.jianguoyun.com/dav/VerseApp/backups/verse-personal-v1.json",
            WebDavSync.buildFileUrl("https://dav.jianguoyun.com/dav/", "/VerseApp/backups/"),
        )
        assertEquals(
            listOf(
                "https://dav.jianguoyun.com/dav/VerseApp/",
                "https://dav.jianguoyun.com/dav/VerseApp/backups/",
            ),
            WebDavSync.buildFolderUrls("https://dav.jianguoyun.com/dav", "/VerseApp/backups"),
        )
    }

    @Test
    fun webDavHttpPasswordIsScopedToTheExactDestination() {
        val url = "http://192.0.2.1:5244/dav/disk"
        val config = WebDavConfig(url, "reader")
        val key = requireNotNull(config.credential.key)
        assertEquals(key, config.copy(serverUrl = "$url/").credential.key)
        assertNotEquals(key, config.copy(username = "another").credential.key)
        assertNotEquals(key, config.copy(serverUrl = url.replace("http:", "https:")).credential.key)
        assertNotEquals(key, config.copy(serverUrl = "$url/other").credential.key)
        assertNull(config.copy(username = "").credential.key)
        assertNull(config.copy(username = "bad:name").credential.key)
        for (invalid in listOf("http://user:pass@example.org", "$url?key=value", "$url#id", "ftp://example.org")) {
            assertNull(config.copy(serverUrl = invalid).credential.key)
        }
        assertEquals("$url/VerseApp/backups/verse-personal-v1.json", WebDavSync.buildFileUrl(url, config.remotePath))
        assertNull(TranslationConfig(openAiBaseUrl = url).chatCredential.key)
    }

    @Test
    fun serviceEndpointsScopedCredentialsTranslationHashesAndSandboxCleanupWork() {
        // Public HTTP, embedded credentials, query strings, and fragments are rejected
        assertNull(directServiceUrl("http://api.openai.com/v1", allowLocal = true))
        assertNull(directServiceUrl("https://user:pass@api.openai.com/v1", allowLocal = true))
        assertNull(directServiceUrl("https://api.openai.com/v1?x=1", allowLocal = true))
        assertNull(directServiceUrl("https://api.openai.com/v1#frag", allowLocal = true))
        // Loopback HTTP is allowed only when explicitly permitted (local Ollama/LM Studio)
        assertNull(directServiceUrl("http://127.0.0.1:11434/v1", allowLocal = false))
        assertEquals("http://127.0.0.1:11434/v1", directServiceUrl("http://127.0.0.1:11434/v1", allowLocal = true).toString())

        // Changing Base URL isolates scoped API keys so an old key is never sent to a new host
        val dir = Files.createTempDirectory("verse-scoped-vault").toFile()
        try {
            val secretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            val store = SecureCredentialStore(File(dir, "vault.enc"), LocalAesGcmCipher(secretKey))
            val cfgA = TranslationConfig(openAiBaseUrl = "https://api.openai.com/v1")
            val cfgB = TranslationConfig(openAiBaseUrl = "https://api.deepseek.com/v1")
            val keyA = cfgA.chatCredential.key!!
            val keyB = cfgB.chatCredential.key!!
            assertNotEquals(keyA, keyB)
            store.put(keyA, "sk-openai-only")
            assertEquals("sk-openai-only", cfgA.chatCredential.read(store))
            assertNull(cfgB.chatCredential.read(store))

            // Dual-hash translation caching distinguishes poem edits and prompt/model changes
            val poem1 = PackPoem("k:1", "zh-Hans", "春晓", "孟浩然", listOf("春眠不觉晓，", "处处闻啼鸟。"))
            val poem2 = poem1.copy(lines = listOf("春眠不觉晓，", "处处闻啼鸟！"))
            assertNotEquals(poem1.translationSourceHash(), poem2.translationSourceHash())
            assertNotEquals(
                cfgA.translationHash("en", PromptStyle.POETIC),
                cfgA.copy(openAiModel = "gpt-4o").translationHash("en", PromptStyle.POETIC),
            )

            // Startup stale sandbox sweep deletes orphaned import files but keeps unrelated files
            val sandbox = File(dir, "import_sandbox").apply { mkdirs() }
            val f1 = File(sandbox, "converted-123.zip").apply { writeText("stale") }
            val f2 = File(sandbox, "external-456.db").apply { writeText("stale") }
            val f3 = File(sandbox, "verse-789.zip").apply { writeText("stale") }
            val keep = File(sandbox, "keep.txt").apply { writeText("keep") }
            cleanStaleImportSandbox(dir)
            assertFalse(f1.exists())
            assertFalse(f2.exists())
            assertFalse(f3.exists())
            assertTrue(keep.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
