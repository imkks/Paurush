package com.imkks.menshealth.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.content.ContentData
import com.imkks.menshealth.content.ContentManifest
import com.imkks.menshealth.content.ManifestItem
import com.imkks.menshealth.content.ManifestPack
import com.imkks.menshealth.domain.DownloadLogic
import com.imkks.menshealth.domain.DownloadRecord
import com.imkks.menshealth.domain.DownloadState
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.AuroraProgressBar
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.components.SecondaryCta
import com.imkks.menshealth.ui.components.SectionTitle
import com.imkks.menshealth.ui.theme.Aurora

/**
 * Downloads & storage (Stitch batch3 08-downloads-storage, plan §6.3).
 *
 * Honesty rules: the storage hero sums real bytes from [downloads] records
 * only (finished files + partials, via DownloadLogic); pack sizes come
 * from the manifest and are labelled as download sizes, never as stored
 * bytes. A placeholder manifest gets one short offline line and no
 * download CTA.
 *
 * Callbacks carry the manifest item + pack id so the coordinator can hand
 * them straight to ContentDownloader (pause/resume need the item's path).
 */
@Composable
fun DownloadsStorageScreen(
    content: ContentData,
    manifest: ContentManifest,
    downloads: Map<String, DownloadRecord>,
    wifiOnly: Boolean,
    onWifiOnlyChange: (Boolean) -> Unit,
    onDownloadPack: (String) -> Unit,
    onPauseItem: (ManifestItem, String) -> Unit,
    onResumeItem: (ManifestItem, String) -> Unit,
    onCancelItem: (String) -> Unit,
    onDeleteItem: (String) -> Unit,
    onBack: () -> Unit,
) {
    val records = downloads.values.toList()
    val totalStored = DownloadLogic.totalStoredBytes(records)
    val storedByPack = DownloadLogic.storedBytesByPack(records)
    val placeholder = manifest.isPlaceholder
    val itemsById: Map<String, Pair<ManifestItem, String>> =
        manifest.packs.flatMap { pack -> pack.items.map { it.id to (it to pack.id) } }.toMap()
    val activeRecords = records
        .filter { it.state != DownloadState.DONE }
        .sortedByDescending { it.updatedAtMillis }
    val doneRecords = records
        .filter { it.state == DownloadState.DONE }
        .sortedBy { itemsById[it.itemId]?.first?.title ?: it.itemId }
    // One primary action on the screen: the podcasts pack when it still has
    // something to download, otherwise the first pack that does. Every
    // other pack gets the quiet secondary treatment.
    val downloadablePacks = if (placeholder) {
        emptyList()
    } else {
        manifest.packs.filter { pack ->
            pack.items.isEmpty() ||
                DownloadLogic.downloadedCount(records, pack.id) < pack.items.size
        }
    }
    val primaryPackId = downloadablePacks.firstOrNull { it.id == "podcasts" }?.id
        ?: downloadablePacks.firstOrNull()?.id
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    AuroraCanvas {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ScreenHeader(
                title = "Downloads & storage",
                subtitle = "${doneRecords.size} downloaded · " +
                    DownloadLogic.formatBytes(totalStored),
                onBack = onBack,
            )

            if (placeholder) {
                Text(
                    text = "Not downloaded. No connection.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = Aurora.Signal,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Library up to date",
                        style = MaterialTheme.typography.labelLarge,
                        color = Aurora.TextMuted,
                    )
                }
            }

            // Storage hero: real bytes only.
            Entrance(index = 0) {
            GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                RitualEyebrow("On this phone")
                Spacer(Modifier.height(8.dp))
                Text(
                    text = DownloadLogic.formatBytes(totalStored),
                    style = MaterialTheme.typography.displaySmall,
                    color = Aurora.TextPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (totalStored == 0L) {
                        "Nothing downloaded yet."
                    } else {
                        val parts = manifest.packs.mapNotNull { pack ->
                            storedByPack[pack.id]?.let {
                                "${packLabel(pack.id)} ${DownloadLogic.formatBytes(it)}"
                            }
                        }
                        parts.joinToString(" · ")
                            .ifBlank { "${doneRecords.size} items · offline" }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                )
            }
            }

            // Wi-Fi-only toggle (profile flag, plan §6.3).
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.toggleable(
                        value = wifiOnly,
                        role = Role.Switch,
                        onValueChange = onWifiOnlyChange,
                    ),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Wi-Fi only",
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "No mobile-data downloads.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = wifiOnly,
                        onCheckedChange = null,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Aurora.OnAccent,
                            checkedTrackColor = Aurora.Crimson,
                            uncheckedThumbColor = Aurora.TextMuted,
                            uncheckedTrackColor = Aurora.GlassFill,
                            uncheckedBorderColor = Aurora.GlassBorder,
                        ),
                    )
                }
            }

            // Per-pack rows with manifest sizes + pack download action.
            SectionTitle("Library packs")
            for (pack in manifest.packs) {
                PackRow(
                    pack = pack,
                    downloads = downloads,
                    storedBytes = storedByPack[pack.id] ?: 0L,
                    placeholder = placeholder,
                    episodeCountHint = if (pack.id == "podcasts") {
                        content.podcasts.size
                    } else {
                        null
                    },
                    isPrimary = pack.id == primaryPackId,
                    onDownloadPack = { onDownloadPack(pack.id) },
                )
            }

            // Active / paused / failed items with per-item controls.
            if (activeRecords.isNotEmpty()) {
                SectionTitle("Downloads")
                for (record in activeRecords) {
                    val itemAndPack = itemsById[record.itemId]
                    DownloadItemRow(
                        record = record,
                        title = itemAndPack?.first?.title ?: record.itemId,
                        onPause = itemAndPack?.let { (item, packId) ->
                            { onPauseItem(item, packId) }
                        },
                        onResume = itemAndPack?.let { (item, packId) ->
                            { onResumeItem(item, packId) }
                        },
                        onCancel = { onCancelItem(record.itemId) },
                        onDelete = { pendingDeleteId = record.itemId },
                    )
                }
            }

            // Finished items: verified on disk, deletable.
            if (doneRecords.isNotEmpty()) {
                SectionTitle("Downloaded")
                for (record in doneRecords) {
                    val title = itemsById[record.itemId]?.first?.title ?: record.itemId
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Aurora.TextPrimary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Downloaded · " +
                                        DownloadLogic.formatBytes(
                                            DownloadLogic.storedBytes(record),
                                        ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Aurora.TextMuted,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            DangerTextAction("Delete") { pendingDeleteId = record.itemId }
                        }
                    }
                }
            }

        }
    }

    val deleteId = pendingDeleteId
    if (deleteId != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("Delete this download?") },
            text = {
                Text("Frees space. Progress kept.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteId = null
                        onDeleteItem(deleteId)
                    },
                ) { Text("Delete", color = Aurora.Error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text("Keep") }
            },
        )
    }
}

@Composable
private fun PackRow(
    pack: ManifestPack,
    downloads: Map<String, DownloadRecord>,
    storedBytes: Long,
    placeholder: Boolean,
    episodeCountHint: Int?,
    isPrimary: Boolean,
    onDownloadPack: () -> Unit,
) {
    val manifestBytes = pack.items.sumOf { it.sizeBytes }
    val doneCount = DownloadLogic.downloadedCount(downloads.values, pack.id)
    val allDone = pack.items.isNotEmpty() && doneCount >= pack.items.size
    val itemCount = episodeCountHint ?: pack.items.size

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GradientArtTile(
                icon = if (pack.id == "podcasts") {
                    Icons.Filled.PlayArrow
                } else {
                    Icons.Filled.Download
                },
                seed = pack.id.hashCode(),
                modifier = Modifier.size(48.dp),
                iconSize = 24.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = packLabel(pack.id),
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append("$itemCount items")
                        if (manifestBytes > 0) {
                            append(" · ${DownloadLogic.formatBytes(manifestBytes)} to download")
                        } else {
                            append(" · size unknown")
                        }
                        if (storedBytes > 0) {
                            append(" · ${DownloadLogic.formatBytes(storedBytes)} on phone")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                )
                if (doneCount > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$doneCount of ${pack.items.size} downloaded",
                        style = MaterialTheme.typography.bodySmall,
                        color = Aurora.TextMuted,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        when {
            placeholder -> Text(
                text = "Unavailable",
                style = MaterialTheme.typography.bodySmall,
                color = Aurora.TextMuted,
            )
            allDone -> Text(
                text = "All downloaded",
                style = MaterialTheme.typography.bodySmall,
                color = Aurora.Signal,
            )
            isPrimary -> PrimaryCta(
                text = buildString {
                    append(
                        if (pack.id == "podcasts") {
                            "Download all podcasts"
                        } else {
                            "Download ${packLabel(pack.id).lowercase()}"
                        },
                    )
                    if (manifestBytes > 0) {
                        append(" (${DownloadLogic.formatBytes(manifestBytes)})")
                    }
                },
                onClick = onDownloadPack,
                modifier = Modifier.fillMaxWidth(),
            )
            else -> SecondaryCta(
                text = if (manifestBytes > 0) {
                    "Download ${packLabel(pack.id).lowercase()} " +
                        "(${DownloadLogic.formatBytes(manifestBytes)})"
                } else {
                    "Download ${packLabel(pack.id).lowercase()}"
                },
                onClick = onDownloadPack,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DownloadItemRow(
    record: DownloadRecord,
    title: String,
    onPause: (() -> Unit)?,
    onResume: (() -> Unit)?,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val fraction = DownloadLogic.progressFraction(record)
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = Aurora.TextPrimary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stateLabel(record),
            style = MaterialTheme.typography.bodySmall,
            color = Aurora.TextMuted,
        )
        if (fraction != null && record.state != DownloadState.CANCELLED) {
            Spacer(Modifier.height(12.dp))
            AuroraProgressBar(
                progress = fraction,
                contentDescription = stateLabel(record),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (DownloadLogic.canPause(record.state) && onPause != null) {
                GlassChip(text = "Pause", onClick = onPause)
            }
            if (DownloadLogic.canResume(record.state) && onResume != null) {
                GlassChip(
                    text = if (record.state == DownloadState.FAILED) "Retry" else "Resume",
                    onClick = onResume,
                )
            }
            if (DownloadLogic.canCancel(record.state)) {
                GlassChip(text = "Cancel", onClick = onCancel)
            }
            if (DownloadLogic.storedBytes(record) > 0 &&
                record.state != DownloadState.DOWNLOADING
            ) {
                DangerTextAction("Delete", onClick = onDelete)
            }
        }
    }
}

private fun stateLabel(record: DownloadRecord): String {
    val downloaded = DownloadLogic.formatBytes(record.bytesDownloaded)
    val total = if (record.totalBytes > 0) {
        " of ${DownloadLogic.formatBytes(record.totalBytes)}"
    } else {
        ""
    }
    return when (record.state) {
        DownloadState.QUEUED -> "Queued"
        DownloadState.DOWNLOADING -> "Downloading · $downloaded$total"
        DownloadState.PAUSED -> "Paused · $downloaded$total"
        DownloadState.FAILED ->
            if (record.bytesDownloaded > 0) {
                "Failed · $downloaded$total kept"
            } else {
                "Failed · tap Retry"
            }
        DownloadState.CANCELLED -> "Cancelled"
        DownloadState.DONE -> "Downloaded · $downloaded"
    }
}

private fun packLabel(packId: String): String = when (packId) {
    "podcasts" -> "Podcasts"
    "fitness-videos" -> "Fitness videos"
    "covers" -> "Cover art"
    else -> packId.replace('-', ' ').replaceFirstChar { it.uppercase() }
}

/**
 * Destructive action, deliberately unlike the glass chips around it:
 * danger-coloured text, no fill, 48dp target. Callers confirm first.
 */
@Composable
private fun DangerTextAction(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = Aurora.Error,
        )
    }
}
