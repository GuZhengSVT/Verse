package org.verse.app.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily
import org.verse.app.AppLocales
import org.verse.app.Appearance
import org.verse.app.LocalFont
import org.verse.app.Prefs
import org.verse.app.R
import org.verse.library.InstalledPack

@Composable
fun ProfileScreen(
    packs: List<InstalledPack>,
    prefs: Prefs,
    hasWebDavPassword: Boolean,
    listState: LazyListState,
    onOpenPacks: () -> Unit,
    onOpenDisplay: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenTranslationSettings: () -> Unit,
    onOpenSync: () -> Unit,
) {
    val context = LocalContext.current
    val versionName = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    LargeTitleList(title = stringResource(R.string.tab_profile), state = listState) {
        item {
            InsetGroup(
                header = stringResource(R.string.reading_settings),
                rows = listOf(
                    {
                        GroupRow(
                            title = stringResource(R.string.manage),
                            icon = VerseIcons.Pack,
                            value = stringResource(R.string.pack_totals, packs.size, packs.sumOf { it.poemCount }),
                            chevron = true,
                            onClick = onOpenPacks,
                        )
                    },
                    {
                        GroupRow(
                            title = stringResource(R.string.settings_display),
                            icon = VerseIcons.TextSize,
                            chevron = true,
                            onClick = onOpenDisplay,
                        )
                    },
                ),
            )
        }
        item(key = "services-group") {
            InsetGroup(
                header = stringResource(R.string.settings_services),
                rows = listOf(
                    {
                        GroupRow(
                            title = stringResource(R.string.translation_settings_title),
                            icon = VerseIcons.Translate,
                            value = stringResource(providerLabelRes(prefs.translation.provider)),
                            chevron = true,
                            onClick = onOpenTranslationSettings,
                        )
                    },
                    {
                        GroupRow(
                            title = stringResource(R.string.sync_backup_title),
                            icon = VerseIcons.Cloud,
                            value = if (hasWebDavPassword) {
                                stringResource(R.string.webdav_configured_short)
                            } else stringResource(R.string.local_only_short),
                            chevron = true,
                            onClick = onOpenSync,
                        )
                    },
                ),
            )
        }

        item {
            InsetGroup(
                modifier = Modifier.padding(top = 24.dp),
                rows = listOf({
                    GroupRow(
                        title = stringResource(R.string.about),
                        icon = VerseIcons.Info,
                        value = versionName,
                        chevron = true,
                        onClick = onOpenAbout,
                    )
                }),
            )
        }
    }
}

@Composable
private fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    action: @Composable () -> Unit = {},
    toolbar: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Verse.colors.background)) {
        Row(
            Modifier.fillMaxWidth().background(Verse.colors.surface).statusBarsPadding()
                .height(52.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleButton(icon = VerseIcons.Back, description = stringResource(R.string.back), onClick = onBack)
            Text(title, style = VerseType.headline, color = Verse.colors.label, modifier = Modifier.weight(1f).padding(start = 8.dp))
            action()
        }
        toolbar()
        LazyColumn(Modifier.fillMaxWidth().weight(1f).navigationBarsPadding()) {
            content()
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
fun DisplaySettingsScreen(
    zhFont: FontFamily,
    enFont: FontFamily,
    prefs: Prefs,
    fonts: List<LocalFont>,
    onUpdatePrefs: ((Prefs) -> Prefs) -> Unit,
    onOpenFonts: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val currentLocale = remember(context) { AppLocales.current(context) }
    var showingLanguage by remember { mutableStateOf(false) }
    val inkDisplay = prefs.inkDisplay
    SettingsPage(stringResource(R.string.settings_display), onBack) {
        item(key = "appearance-group") {
            val appearanceLabels = listOf(
                stringResource(R.string.appearance_system),
                stringResource(R.string.appearance_light),
                stringResource(R.string.appearance_dark),
            )
            val localeName = when (currentLocale) {
                "zh-Hans" -> stringResource(R.string.lang_zh_hans)
                "en" -> stringResource(R.string.lang_en)
                else -> stringResource(R.string.appearance_system)
            }
            val fontCount = fonts.size
            val fontCountLabel = pluralStringResource(R.plurals.fonts, fontCount, fontCount)
            InsetGroup(
                modifier = Modifier.padding(top = 16.dp),
                footer = if (inkDisplay) stringResource(R.string.ink_display) else if (!BLUR_SUPPORTED) stringResource(R.string.blur_unavailable_note) else null,
                rows = buildList<@Composable () -> Unit> {
                    add {
                        val label = stringResource(R.string.ink_mode)
                        GroupRow(
                            title = label,
                            icon = VerseIcons.Contrast,
                            onClick = { onUpdatePrefs { it.copy(inkDisplay = !it.inkDisplay) } },
                            trailing = {
                                VerseSwitch(inkDisplay, { enabled ->
                                    onUpdatePrefs { it.copy(inkDisplay = enabled) }
                                }, label)
                            },
                        )
                    }
                    if (!inkDisplay) add {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VerseIcon(VerseIcons.Moon, null, tint = Verse.colors.accent, size = 22.dp)
                                Text(
                                    stringResource(R.string.appearance),
                                    style = VerseType.body,
                                    color = Verse.colors.label,
                                    modifier = Modifier.padding(start = 16.dp),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            SegmentedControl(
                                options = appearanceLabels,
                                selected = prefs.appearance.ordinal,
                                onSelect = { idx ->
                                    val chosen = Appearance.entries[idx]
                                    onUpdatePrefs { it.copy(appearance = chosen) }
                                },
                            )
                        }
                    }
                    add {
                        GroupRow(
                            title = stringResource(R.string.app_language),
                            icon = VerseIcons.Globe,
                            value = localeName,
                            chevron = true,
                            onClick = { showingLanguage = true },
                        )
                    }
                    add {
                        GroupRow(
                            title = stringResource(R.string.font_workshop),
                            icon = VerseIcons.TextSize,
                            value = fontCountLabel,
                            chevron = true,
                            onClick = onOpenFonts,
                        )
                    }
                    if (!inkDisplay) add {
                        val reduceLabel = stringResource(R.string.reduce_transparency)
                        GroupRow(
                            title = reduceLabel,
                            subtitle = stringResource(R.string.reduce_transparency_sub),
                            icon = VerseIcons.Contrast,
                            trailing = {
                                VerseSwitch(
                                    checked = prefs.reduceTransparency || !BLUR_SUPPORTED,
                                    onCheckedChange = { enabled ->
                                        if (BLUR_SUPPORTED) onUpdatePrefs { it.copy(reduceTransparency = enabled) }
                                    },
                                    description = reduceLabel,
                                )
                            },
                        )
                    }
                },
            )
        }
        item(key = "reading-type") {
            ReadingControls(prefs.reader, zhFont, enFont) { change ->
                onUpdatePrefs { it.copy(reader = change(it.reader)) }
            }
        }
        if (!inkDisplay) item(key = "palette") {
            SectionHeader(stringResource(R.string.app_palette))
            PalettePicker(prefs.palette) { chosen -> onUpdatePrefs { it.copy(palette = chosen) } }
        }
    }
    if (showingLanguage) {
        LanguageSheet(
            selected = currentLocale,
            onSelect = { tag ->
                showingLanguage = false
                if (activity != null) AppLocales.apply(activity, tag)
            },
            onDismiss = { showingLanguage = false },
        )
    }
}

@Composable
private fun PackText(label: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, style = VerseType.body, color = Verse.colors.label)
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(text, style = VerseType.footnote, color = Verse.colors.secondaryLabel)
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val versionName = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    val unicodeLicense = remember {
        runCatching { context.assets.open("licenses/Unicode.txt").bufferedReader().use { it.readText() } }
            .getOrDefault("")
    }
    SettingsPage(stringResource(R.string.about), onBack) {
        item {
            InsetGroup(
                header = stringResource(R.string.version_and_licenses),
                rows = listOfNotNull(
                    { PackText(stringResource(R.string.app_name), stringResource(R.string.about_summary, versionName)) },
                    { PackText(stringResource(R.string.local_first_title), stringResource(R.string.local_first_body)) },
                    unicodeLicense.takeIf { it.isNotBlank() }?.let { text ->
                        { PackText(stringResource(R.string.unicode_license_title), text) }
                    },
                ),
            )
        }
    }
}

@Composable
fun PackSettingsScreen(
    packs: List<InstalledPack>,
    onAddPack: () -> Unit,
    onCreatePrivatePack: (String, String, String, String) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onUninstall: (Set<String>) -> Unit,
    onBack: () -> Unit,
) {
    var inspectingId by rememberSaveable { mutableStateOf<String?>(null) }
    var showingQuickPack by remember { mutableStateOf(false) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var removal by remember { mutableStateOf(emptyList<InstalledPack>()) }
    val ids = packs.map { it.manifest.packId }.toSet()
    val chosen = selected.intersect(ids)
    fun finishSelection() {
        selecting = false
        selected = emptySet()
    }
    BackHandler(enabled = selecting) { finishSelection() }
    SettingsPage(
        title = stringResource(R.string.manage),
        onBack = { if (selecting) finishSelection() else onBack() },
        action = {
            if (packs.isNotEmpty()) {
                TextButton(onClick = { if (selecting) finishSelection() else selecting = true }) {
                    Text(stringResource(if (selecting) R.string.cancel else R.string.select_packs))
                }
            }
        },
        toolbar = {
            if (selecting) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = { selected = if (chosen == ids) emptySet() else ids }) {
                        Text(stringResource(if (chosen == ids) R.string.deselect_all_packs else R.string.select_all_packs))
                    }
                    TextButton(
                        enabled = chosen.isNotEmpty(),
                        onClick = { removal = packs.filter { it.manifest.packId in chosen } },
                    ) {
                        Text(stringResource(R.string.remove_packs, chosen.size),
                            color = if (chosen.isEmpty()) Verse.colors.tertiaryLabel else Verse.colors.destructive)
                    }
                }
            }
        },
    ) {
        item("pack-actions") {
            if (!selecting) {
                InsetGroup(
                    modifier = Modifier.padding(top = 16.dp),
                    rows = listOf(
                        {
                            GroupRow(
                                title = stringResource(R.string.add_pack),
                                subtitle = stringResource(R.string.multi_pack_hint),
                                icon = VerseIcons.Import,
                                titleColor = Verse.colors.accent,
                                onClick = onAddPack,
                            )
                        },
                        {
                            GroupRow(
                                title = stringResource(R.string.create_private_pack),
                                subtitle = stringResource(R.string.create_private_pack_sub),
                                icon = VerseIcons.Write,
                                onClick = { showingQuickPack = true },
                            )
                        },
                    ),
                )
            }
            SectionHeader(stringResource(R.string.pack_totals, packs.size, packs.sumOf { it.poemCount }))
        }
        items(packs.size, key = { "pack:" + packs[it].manifest.packId }) { index ->
            val pack = packs[index]
            val m = pack.manifest
            val id = m.packId
            val checked = id in chosen
            fun toggle() { selected = if (checked) chosen - id else chosen + id }
            InsetGroup(
                modifier = Modifier.padding(bottom = 8.dp),
                rows = listOf({
                    GroupRow(
                        title = m.name,
                        subtitle = pluralStringResource(R.plurals.poems, pack.poemCount, pack.poemCount) +
                            " · " + m.contentVersion,
                        icon = VerseIcons.Pack,
                        iconTint = if (pack.enabled) Verse.colors.accent else Verse.colors.tertiaryLabel,
                        onClick = { if (selecting) toggle() else inspectingId = id },
                        trailing = {
                            if (selecting) {
                                Checkbox(checked, onCheckedChange = { toggle() })
                            } else {
                                VerseSwitch(
                                    checked = pack.enabled,
                                    onCheckedChange = { onSetEnabled(id, it) },
                                    description = stringResource(R.string.enable_pack, m.name),
                                )
                            }
                        },
                    )
                }),
            )
        }
        if (!selecting) item { SectionFooter(stringResource(R.string.packs_footer)) }
    }

    packs.firstOrNull { it.manifest.packId == inspectingId }?.let { pack ->
        PackDetailSheet(
            pack = pack,
            onDismiss = { inspectingId = null },
            onRequestUninstall = {
                inspectingId = null
                removal = listOf(pack)
            },
        )
    }
    if (removal.isNotEmpty()) {
        AlertDialog(
            modifier = Modifier.inkOutline(androidx.compose.material3.MaterialTheme.shapes.extraLarge),
            onDismissRequest = { removal = emptyList() },
            title = {
                Text(if (removal.size == 1) stringResource(R.string.uninstall_title, removal.first().manifest.name)
                    else stringResource(R.string.uninstall_many_title, removal.size))
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (removal.size > 1) {
                        Text(removal.joinToString("\n") { it.manifest.name })
                        Spacer(Modifier.height(12.dp))
                    }
                    Text(stringResource(R.string.uninstall_body))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUninstall(removal.map { it.manifest.packId }.toSet())
                        removal = emptyList()
                        finishSelection()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Verse.colors.destructive),
                ) { Text(stringResource(R.string.uninstall)) }
            },
            dismissButton = {
                TextButton(onClick = { removal = emptyList() }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (showingQuickPack) {
        QuickPackSheet(
            onCreate = { name, author, lang, raw ->
                showingQuickPack = false
                onCreatePrivatePack(name, author, lang, raw)
            },
            onDismiss = { showingQuickPack = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickPackSheet(
    onCreate: (name: String, author: String, lang: String, rawText: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    var name by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var langIdx by remember { mutableIntStateOf(0) }
    var rawText by remember { mutableStateOf("") }
    val langs = listOf("zh-Hans", "zh-Hant", "en")
    var customLang by remember { mutableStateOf("") }
    val lang = langs.getOrNull(langIdx) ?: customLang.trim()
    val validLang = org.verse.library.pack.isPoemLanguage(lang)

    ModalBottomSheet(
        modifier = Modifier.inkOutline(SheetShape),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = colors.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = VerseSpace.page)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.create_private_pack),
                    style = VerseType.title3,
                    color = colors.label,
                    modifier = Modifier.weight(1f),
                )
                CircleButton(
                    icon = VerseIcons.Close,
                    description = stringResource(R.string.close),
                    container = colors.fill,
                    size = 36.dp,
                    iconSize = 18.dp,
                    onClick = onDismiss,
                )
            }
            Text(
                stringResource(R.string.quick_pack_hint),
                style = VerseType.footnote,
                color = colors.secondaryLabel,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 48) name = it },
                label = { Text(stringResource(R.string.quick_pack_name)) },
                singleLine = true,
                shape = GroupShape,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = author,
                onValueChange = { if (it.length <= 48) author = it },
                label = { Text(stringResource(R.string.quick_pack_author)) },
                singleLine = true,
                shape = GroupShape,
                modifier = Modifier.fillMaxWidth(),
            )
            SegmentedControl(
                options = listOf(
                    stringResource(R.string.lang_zh_hans),
                    stringResource(R.string.lang_zh_hant),
                    stringResource(R.string.lang_en),
                    stringResource(R.string.lang_other),
                ),
                selected = langIdx,
                onSelect = { langIdx = it },
            )
            if (langIdx == langs.size) {
                OutlinedTextField(
                    value = customLang,
                    onValueChange = { customLang = it.take(16) },
                    label = { Text(stringResource(R.string.poem_language_code)) },
                    isError = customLang.isNotEmpty() && !validLang,
                    singleLine = true,
                    shape = GroupShape,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                label = { Text(stringResource(R.string.quick_pack_body_label)) },
                placeholder = { Text(stringResource(R.string.quick_pack_body_placeholder)) },
                minLines = 6,
                maxLines = 12,
                shape = GroupShape,
                modifier = Modifier.fillMaxWidth(),
            )
            PrimaryButton(
                text = stringResource(R.string.quick_pack_build_import),
                icon = VerseIcons.Check,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (name.isBlank() || rawText.isBlank() || !validLang) return@PrimaryButton
                    haptics(Haptic.Confirm)
                    onCreate(name.trim(), author.trim(), lang, rawText)
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PackDetailSheet(
    pack: InstalledPack,
    onDismiss: () -> Unit,
    onRequestUninstall: () -> Unit,
) {
    val m = pack.manifest
    ModalBottomSheet(
        modifier = Modifier.inkOutline(SheetShape),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = Verse.colors.background,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(m.name, style = VerseType.title3, color = Verse.colors.label, modifier = Modifier.weight(1f))
                CircleButton(
                    icon = VerseIcons.Close,
                    description = stringResource(R.string.close),
                    container = Verse.colors.fill,
                    size = 36.dp,
                    iconSize = 18.dp,
                    onClick = onDismiss,
                )
            }
            InsetGroup(
                header = stringResource(R.string.pack_details),
                rows = listOfNotNull(
                    { PackText(stringResource(R.string.pack_id), m.packId) },
                    { GroupRow(stringResource(R.string.pack_version), value = m.contentVersion) },
                    {
                        GroupRow(
                            stringResource(R.string.pack_count),
                            value = pluralStringResource(R.plurals.poems, pack.poemCount, pack.poemCount),
                        )
                    },
                    { PackText(stringResource(R.string.pack_languages), m.languages.joinToString(", ")) },
                    { GroupRow(stringResource(R.string.pack_license), value = "${m.license} · ${m.jurisdictionTier}") },
                    { PackText(stringResource(R.string.pack_attribution), m.attribution) },
                    m.sourceUrl?.let { url -> { PackText(stringResource(R.string.source), url) } },
                ),
            )
            Spacer(Modifier.height(16.dp))
            InsetGroup(
                rows = listOf {
                    GroupRow(
                        title = stringResource(R.string.uninstall),
                        icon = VerseIcons.Trash,
                        iconTint = Verse.colors.destructive,
                        titleColor = Verse.colors.destructive,
                        onClick = onRequestUninstall,
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageSheet(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        modifier = Modifier.inkOutline(SheetShape),
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = Verse.colors.background,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 24.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = VerseSpace.page, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.app_language), style = VerseType.title3, color = Verse.colors.label, modifier = Modifier.weight(1f))
                CircleButton(
                    icon = VerseIcons.Close,
                    description = stringResource(R.string.close),
                    container = Verse.colors.fill,
                    size = 36.dp,
                    iconSize = 18.dp,
                    onClick = onDismiss,
                )
            }
            Spacer(Modifier.height(8.dp))
            val labels = mapOf(
                AppLocales.SYSTEM to stringResource(R.string.appearance_system),
                "zh-Hans" to stringResource(R.string.lang_zh_hans),
                "en" to stringResource(R.string.lang_en),
            )
            InsetGroup(
                footer = stringResource(R.string.language_footer),
                rows = AppLocales.supported.map { tag ->
                    {
                        GroupRow(
                            title = labels[tag] ?: tag,
                            onClick = { onSelect(tag) },
                            trailing = {
                                if (selected == tag) {
                                    VerseIcon(VerseIcons.Check, null, tint = Verse.colors.accent, size = 18.dp)
                                }
                            },
                        )
                    }
                },
            )
        }
    }
}

