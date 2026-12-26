package org.verse.app

import kotlinx.serialization.json.Json
import org.verse.library.pack.PackPoem

/** Content identity survives a repack that only changes tags or other poems. Keep stanza breaks. */
internal fun PackPoem.translationSourceHash(): String = fingerprint(
    "poem-v1", canonicalKey, lang, title, subtitle.orEmpty(), author, era.orEmpty(), Json.encodeToString(lines),
)

/** Increase the recipe version if the fixed request template or parsing rules change.
 * The digest is the only additional configuration data sent to Room. No API keys are inputs. */
internal fun TranslationConfig.translationHash(target: String, style: PromptStyle): String {
    val recipe = when (provider) {
        TranslationProviderId.OPENAI -> fingerprint(
            chatUrl?.toString().orEmpty(), openAiModel.trim(), style.wireId, promptFor(style),
        )
        TranslationProviderId.LIBRETRANSLATE -> libreUrl?.toString().orEmpty()
        TranslationProviderId.YOUDAO -> youdaoAppKey.trim()
        TranslationProviderId.AZURE -> azureRegion.trim()
        TranslationProviderId.DEEPL, TranslationProviderId.GOOGLE -> ""
    }
    return fingerprint("verse-translation-v1", provider.wireId, target, recipe)
}
