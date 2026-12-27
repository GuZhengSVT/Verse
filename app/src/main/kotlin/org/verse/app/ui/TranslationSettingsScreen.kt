package org.verse.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.verse.app.CredentialBinding
import org.verse.app.PromptStyle
import org.verse.app.R
import org.verse.app.TranslationConfig
import org.verse.app.TranslationProviderId
import org.verse.app.credential

/**
 * BYOK multi-engine & OpenAI-compatible AI translation settings (PLAN §2.2 Module 5 & §4.4).
 * Non-secret endpoints & prompts live in PrefStore; secrets are encrypted via Android Keystore AES-256-GCM.
 */
@Composable
fun TranslationSettingsScreen(
    config: TranslationConfig,
    configuredKeys: Set<String>,
    onUpdateConfig: ((TranslationConfig) -> TranslationConfig) -> Unit,
    onSaveSecret: (key: String, value: String?) -> Unit,
    onClearAllSecrets: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var confirmClear by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        // Header bar
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(
                icon = VerseIcons.Back,
                description = stringResource(R.string.back),
                onClick = onBack,
            )
            Text(
                stringResource(R.string.translation_settings_title),
                style = VerseType.headline,
                color = colors.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Spacer(Modifier.padding(end = 48.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottom + 36.dp),
        ) {
            // Provider picker
            item(key = "provider-select") {
                SectionHeader(stringResource(R.string.active_provider_header))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = VerseSpace.page, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TranslationProviderId.entries.forEach { provider ->
                        val selected = config.provider == provider
                        Box(
                            Modifier
                                .heightIn(min = 40.dp)
                                .clip(CapsuleShape)
                                .background(if (selected) colors.accent else colors.fill)
                                .clickable {
                                    haptics(Haptic.Tick)
                                    onUpdateConfig { it.copy(provider = provider) }
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stringResource(providerLabelRes(provider)),
                                style = VerseType.footnote.copy(fontWeight = FontWeight.Medium),
                                color = if (selected) Color.White else colors.label,
                            )
                        }
                    }
                }
                Text(
                    stringResource(providerGuideRes(config.provider)),
                    style = VerseType.caption,
                    color = colors.secondaryLabel,
                    modifier = Modifier.padding(horizontal = VerseSpace.page + 4.dp, vertical = 8.dp),
                )
            }

            // Provider-specific configuration card
            item(key = "provider-config") {
                Column(
                    Modifier
                        .padding(horizontal = VerseSpace.page, vertical = 6.dp)
                        .fillMaxWidth()
                        .clip(GroupShape)
                        .background(colors.surface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (config.provider) {
                        TranslationProviderId.OPENAI -> {
                            OutlinedTextField(
                                value = config.openAiBaseUrl,
                                onValueChange = { v -> onUpdateConfig { it.copy(openAiBaseUrl = v) } },
                                label = { Text(stringResource(R.string.openai_base_url)) },
                                placeholder = { Text("https://api.openai.com/v1") },
                                singleLine = true,
                                shape = GroupShape,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = config.openAiModel,
                                onValueChange = { v -> onUpdateConfig { it.copy(openAiModel = v) } },
                                label = { Text(stringResource(R.string.openai_model)) },
                                placeholder = { Text("gpt-4o-mini / deepseek-chat / gemini-2.5-flash") },
                                singleLine = true,
                                shape = GroupShape,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        TranslationProviderId.AZURE -> {
                            OutlinedTextField(
                                value = config.azureRegion,
                                onValueChange = { v -> onUpdateConfig { it.copy(azureRegion = v) } },
                                label = { Text(stringResource(R.string.azure_region_label)) },
                                placeholder = { Text("eastasia / global") },
                                singleLine = true,
                                shape = GroupShape,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        TranslationProviderId.GOOGLE, TranslationProviderId.DEEPL -> Unit
                        TranslationProviderId.YOUDAO -> {
                            OutlinedTextField(
                                value = config.youdaoAppKey,
                                onValueChange = { v -> onUpdateConfig { it.copy(youdaoAppKey = v) } },
                                label = { Text(stringResource(R.string.youdao_app_key)) },
                                singleLine = true,
                                shape = GroupShape,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        TranslationProviderId.LIBRETRANSLATE -> {
                            OutlinedTextField(
                                value = config.libreEndpoint,
                                onValueChange = { v -> onUpdateConfig { it.copy(libreEndpoint = v) } },
                                label = { Text(stringResource(R.string.libre_endpoint_label)) },
                                placeholder = { Text("https://libretranslate.example.com") },
                                singleLine = true,
                                shape = GroupShape,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    val keyLabel = when (config.provider) {
                        TranslationProviderId.OPENAI -> R.string.api_key_label
                        TranslationProviderId.AZURE -> R.string.azure_key_label
                        TranslationProviderId.GOOGLE -> R.string.google_key_label
                        TranslationProviderId.DEEPL -> R.string.deepl_key_label
                        TranslationProviderId.YOUDAO -> R.string.youdao_app_secret
                        TranslationProviderId.LIBRETRANSLATE -> R.string.libre_key_optional
                    }
                    SecretKeyEditor(
                        label = stringResource(keyLabel),
                        binding = config.credential,
                        configuredKeys = configuredKeys,
                        onSave = onSaveSecret,
                    )
                }
            }

            // Default target language & style
            item(key = "defaults") {
                SectionHeader(stringResource(R.string.translation_defaults_header))
                InsetGroup(
                    rows = listOf(
                        {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Text(stringResource(R.string.default_target_lang), style = VerseType.subhead, color = colors.label)
                                val options = listOf("auto", "zh-Hans", "en")
                                SegmentedControl(
                                    options = listOf(
                                        stringResource(R.string.target_auto),
                                        stringResource(R.string.lang_zh_hans),
                                        stringResource(R.string.lang_en),
                                    ),
                                    selected = options.indexOf(config.targetLang).coerceAtLeast(0),
                                    onSelect = { idx -> onUpdateConfig { it.copy(targetLang = options[idx]) } },
                                )
                            }
                        },
                        {
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Text(stringResource(R.string.default_prompt_style), style = VerseType.subhead, color = colors.label)
                                SegmentedControl(
                                    options = listOf(
                                        stringResource(R.string.style_literal),
                                        stringResource(R.string.style_poetic),
                                        stringResource(R.string.style_vernacular),
                                    ),
                                    selected = config.promptStyle.ordinal,
                                    onSelect = { idx -> onUpdateConfig { it.copy(promptStyle = PromptStyle.entries[idx]) } },
                                )
                            }
                        },
                    ),
                )
            }

            // Editable 3 Poetry System Prompts
            item(key = "prompts") {
                SectionHeader(stringResource(R.string.poetry_prompts_header))
                Column(
                    Modifier
                        .padding(horizontal = VerseSpace.page)
                        .fillMaxWidth()
                        .clip(GroupShape)
                        .background(colors.surface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = config.promptLiteral,
                        onValueChange = { v -> onUpdateConfig { it.copy(promptLiteral = v) } },
                        label = { Text(stringResource(R.string.style_literal)) },
                        minLines = 2,
                        maxLines = 4,
                        shape = GroupShape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = config.promptPoetic,
                        onValueChange = { v -> onUpdateConfig { it.copy(promptPoetic = v) } },
                        label = { Text(stringResource(R.string.style_poetic)) },
                        minLines = 2,
                        maxLines = 4,
                        shape = GroupShape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = config.promptVernacular,
                        onValueChange = { v -> onUpdateConfig { it.copy(promptVernacular = v) } },
                        label = { Text(stringResource(R.string.style_vernacular)) },
                        minLines = 2,
                        maxLines = 4,
                        shape = GroupShape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SecondaryButton(
                        text = stringResource(R.string.reset_prompts),
                        onClick = {
                            haptics(Haptic.Tick)
                            onUpdateConfig {
                                it.copy(
                                    promptLiteral = TranslationConfig.DEFAULT_PROMPT_LITERAL,
                                    promptPoetic = TranslationConfig.DEFAULT_PROMPT_POETIC,
                                    promptVernacular = TranslationConfig.DEFAULT_PROMPT_VERNACULAR,
                                )
                            }
                        },
                    )
                }
            }

            // Security footer & Clear Keys
            item(key = "security") {
                Spacer(Modifier.height(16.dp))
                InsetGroup(
                    header = stringResource(R.string.security_vault_header),
                    footer = stringResource(R.string.security_vault_footer),
                    rows = listOf(
                        {
                            GroupRow(
                                title = stringResource(R.string.clear_all_keys),
                                icon = VerseIcons.Trash,
                                iconTint = colors.destructive,
                                titleColor = colors.destructive,
                                onClick = { confirmClear = true },
                            )
                        },
                    ),
                )
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            modifier = Modifier.inkOutline(androidx.compose.material3.MaterialTheme.shapes.extraLarge),
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_all_keys)) },
            text = { Text(stringResource(R.string.clear_all_keys_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        haptics(Haptic.Reject)
                        onClearAllSecrets()
                    },
                ) { Text(stringResource(R.string.delete), color = colors.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
internal fun SecretKeyEditor(
    label: String,
    binding: CredentialBinding,
    configuredKeys: Set<String>,
    onSave: (key: String, value: String?) -> Unit,
    enabled: Boolean = true,
    destinationHint: String = stringResource(R.string.secret_destination_required),
    saveLabel: String = stringResource(R.string.save_key),
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    var draft by remember(binding) { mutableStateOf("") }
    val isSaved = binding.isSaved(configuredKeys)
    val hasOtherKey = !isSaved && configuredKeys.any(binding::owns)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasOtherKey) {
            Text(
                text = stringResource(R.string.secret_rebind),
                style = VerseType.footnote,
                color = colors.secondaryLabel,
            )
        }
        if (binding.key == null) {
            Text(
                text = destinationHint,
                style = VerseType.footnote,
                color = colors.secondaryLabel,
            )
        }
        OutlinedTextField(
            enabled = enabled && binding.key != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            value = draft,
            onValueChange = { if (it.length <= 4096) draft = it },
            label = { Text(label) },
            placeholder = {
                Text(stringResource(if (isSaved) R.string.secret_saved_placeholder else R.string.secret_enter_placeholder))
            },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            shape = GroupShape,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(if (isSaved) R.string.secret_saved_badge else R.string.secret_not_set_badge),
                style = VerseType.caption,
                color = if (isSaved) colors.accent else colors.secondaryLabel,
                modifier = Modifier.weight(1f),
            )
            if (enabled && (isSaved || hasOtherKey)) {
                TextButton(
                    onClick = {
                        haptics(Haptic.Reject)
                        draft = ""
                        onSave(binding.slot, null)
                    },
                ) { Text(stringResource(R.string.clear_key), color = colors.destructive) }
            }
            if (enabled && draft.isNotBlank() && binding.key != null) {
                PrimaryButton(
                    text = saveLabel,
                    icon = VerseIcons.Lock,
                    onClick = {
                        haptics(Haptic.Confirm)
                        onSave(binding.key, draft)
                        draft = ""
                    },
                )
            }
        }
    }
}

private fun providerGuideRes(provider: TranslationProviderId): Int = when (provider) {
    TranslationProviderId.OPENAI -> R.string.guide_openai
    TranslationProviderId.AZURE -> R.string.guide_azure
    TranslationProviderId.GOOGLE -> R.string.guide_google
    TranslationProviderId.DEEPL -> R.string.guide_deepl
    TranslationProviderId.YOUDAO -> R.string.guide_youdao
    TranslationProviderId.LIBRETRANSLATE -> R.string.guide_libretranslate
}
