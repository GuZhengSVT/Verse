package org.verse.app.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.verse.app.R
import org.verse.app.WebDavConfig
import org.verse.app.credential
import org.verse.app.directHttpUrl

/**
 * Decentralized WebDAV sync & local offline JSON snapshot backup screen (PLAN §4.4).
 * Syncs favorites, excerpts, custom anthologies, and tombstones without any central server.
 */
@Composable
fun SyncScreen(
    config: WebDavConfig,
    configuredKeys: Set<String>,
    syncing: Boolean,
    syncStatus: String?,
    onUpdateConfig: ((WebDavConfig) -> WebDavConfig) -> Unit,
    onSavePassword: (String, String?) -> Unit,
    onTestConnection: () -> Unit,
    onSyncNow: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = Verse.colors
    val haptics = rememberHaptics()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val binding = config.credential
    val canSync = binding.isSaved(configuredKeys) && !syncing
    val usesHttp = directHttpUrl(config.serverUrl)?.isHttps == false
    var httpConfirmed by remember(binding) { mutableStateOf(false) }
    var pendingAction by remember(binding) { mutableStateOf<(() -> Unit)?>(null) }

    fun runWebDav(action: () -> Unit) {
        if (usesHttp && !httpConfirmed) pendingAction = action else action()
    }

    if (pendingAction != null && canSync) {
        AlertDialog(
            onDismissRequest = { pendingAction = null },
            title = { Text(stringResource(R.string.webdav_http_confirm)) },
            text = { Text(stringResource(R.string.webdav_http_warning)) },
            confirmButton = {
                TextButton(onClick = {
                    httpConfirmed = true
                    pendingAction?.invoke()
                    pendingAction = null
                }) { Text(stringResource(R.string.webdav_http_continue), color = colors.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { pendingAction = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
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
                stringResource(R.string.sync_backup_title),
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
            // Section 1: WebDAV Decentralized Sync
            item(key = "webdav") {
                SectionHeader(stringResource(R.string.webdav_section))
                Column(
                    Modifier
                        .padding(horizontal = VerseSpace.page)
                        .fillMaxWidth()
                        .clip(GroupShape)
                        .background(colors.surface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.webdav_intro),
                        style = VerseType.footnote,
                        color = colors.secondaryLabel,
                    )
                    OutlinedTextField(
                        value = config.serverUrl,
                        enabled = !syncing,
                        onValueChange = { v -> onUpdateConfig { it.copy(serverUrl = v) } },
                        label = { Text(stringResource(R.string.webdav_server_url)) },
                        placeholder = { Text("https://dav.jianguoyun.com/dav") },
                        singleLine = true,
                        shape = GroupShape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = config.username,
                        enabled = !syncing,
                        onValueChange = { v -> onUpdateConfig { it.copy(username = v) } },
                        label = { Text(stringResource(R.string.webdav_username)) },
                        singleLine = true,
                        shape = GroupShape,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (usesHttp) {
                        Text(
                            stringResource(R.string.webdav_http_warning),
                            style = VerseType.footnote,
                            color = colors.destructive,
                        )
                    }
                    SecretKeyEditor(
                        label = stringResource(R.string.webdav_password),
                        binding = binding,
                        configuredKeys = configuredKeys,
                        onSave = onSavePassword,
                        destinationHint = stringResource(R.string.webdav_destination_required),
                        saveLabel = stringResource(R.string.webdav_save_password),
                        enabled = !syncing,
                    )
                    OutlinedTextField(
                        value = config.remotePath,
                        enabled = !syncing,
                        onValueChange = { v -> onUpdateConfig { it.copy(remotePath = v) } },
                        label = { Text(stringResource(R.string.webdav_remote_path)) },
                        placeholder = { Text("/VerseApp/backups") },
                        singleLine = true,
                        shape = GroupShape,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (config.lastSyncedAt > 0L) {
                        val formatted = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                            .withZone(ZoneId.systemDefault())
                            .format(Instant.ofEpochMilli(config.lastSyncedAt))
                        Text(
                            stringResource(R.string.webdav_last_sync, formatted),
                            style = VerseType.caption,
                            color = colors.secondaryLabel,
                        )
                    }

                    if (syncing) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!inkDisplay) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.accent)
                            Text(stringResource(R.string.webdav_syncing), style = VerseType.footnote, color = colors.secondaryLabel)
                        }
                    } else if (!syncStatus.isNullOrBlank()) {
                        Text(syncStatus, style = VerseType.footnote, color = colors.accent)
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(
                            text = stringResource(R.string.webdav_test),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (!canSync) return@SecondaryButton
                                haptics(Haptic.Tick)
                                runWebDav(onTestConnection)
                            },
                        )
                        PrimaryButton(
                            text = stringResource(R.string.webdav_sync_now),
                            icon = VerseIcons.Cloud,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (!canSync) return@PrimaryButton
                                haptics(Haptic.Confirm)
                                runWebDav(onSyncNow)
                            },
                        )
                    }
                }
            }

            // Section 2: Local Offline Backup / Restore (JSON Snapshot)
            item(key = "local-backup") {
                Spacer(Modifier.height(16.dp))
                InsetGroup(
                    header = stringResource(R.string.local_backup_section),
                    footer = stringResource(R.string.local_backup_footer),
                    rows = listOf(
                        {
                            GroupRow(
                                title = stringResource(R.string.export_local_backup),
                                subtitle = stringResource(R.string.export_local_backup_sub),
                                icon = VerseIcons.Download,
                                onClick = {
                                    haptics(Haptic.Tick)
                                    onExportBackup()
                                },
                            )
                        },
                        {
                            GroupRow(
                                title = stringResource(R.string.import_local_backup),
                                subtitle = stringResource(R.string.import_local_backup_sub),
                                icon = VerseIcons.Import,
                                onClick = {
                                    haptics(Haptic.Tick)
                                    onImportBackup()
                                },
                            )
                        },
                    ),
                )
            }
        }
    }
}
