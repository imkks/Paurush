package com.imkks.menshealth.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.content.ContentData
import com.imkks.menshealth.content.ContentManifest
import com.imkks.menshealth.content.ManifestItem
import com.imkks.menshealth.content.ManifestPack
import com.imkks.menshealth.domain.DownloadLogic
import com.imkks.menshealth.domain.DownloadRecord
import com.imkks.menshealth.domain.DownloadState
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.components.SectionTitle
import com.imkks.menshealth.ui.theme.Aurora

/**
 * Downloads & storage (Stitch batch3 08-downloads-storage, plan §6.3).
 *
 * Honesty rules: the storage hero sums real bytes from [downloads] records
 * only (finished files + partials, via DownloadLogic); pack sizes come
 * from the manifest and are labelled as download sizes, never as stored
 * bytes. While the manifest is the placeholder, a banner says downloads
 * arrive after the Cloudflare publish and no "library up to date" chip or
 * download CTA pretends otherwise.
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
                subtitle = "Offline library, under your control",
                onBack = onBack,
            )

            if (placeholder) {
                GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                    Text(
                        text = "Library server not configured yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Downloads will be available after the library is " +
                            "published to Cloudflare. Sizes below are the real " +
                            "episode sizes from the catalogue; nothing can " +
                            "download until then, and no storage is being used.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextMuted,
                    )
                }
            } else {
                Row {
                    GlassChip(text = "Library up to date", selected = true)
                }
            }

            // Storage hero: real bytes only.
            Entrance(index = 0) {
            GlassCard(modifier = Modifier.fillMaxWidth(), strong = true) {
                RitualEyebrow("On this phone · offline library")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = DownloadLogic.formatBytes(totalStored),
                    style = MaterialTheme.typography.displaySmall,
                    color = Aurora.TextPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (totalStored == 0L) {
                        "Nothing downloaded yet. Downloaded episodes and videos " +
                            "play offline, including in airplane mode."
                    } else {
                        val parts = manifest.packs.mapNotNull { pack ->
                            storedByPack[pack.id]?.let {
                                "${packLabel(pack.id)} ${DownloadLogic.formatBytes(it)}"
                            }
                        }
                        parts.joinToString(" · ").ifBlank { "Downloaded library" }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                )
                Spacer(Modifier.height(14.dp))
                ProofLine(
                    if (totalStored == 0L) {
                        "Streaming works now; downloads add airplane-mode play"
                    } else {
                        "${doneRecords.size} ${if (doneRecords.size == 1) "item" else "items"} " +
                            "ready offline, including in airplane mode"
                    },
                )
            }
            }

            // Wi-Fi-only toggle (profile flag, plan §6.3).
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Wi-Fi only",
                            style = MaterialTheme.typography.titleMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Never download media on mobile data. " +
                                "Paused downloads resume on Wi-Fi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = wifiOnly,
                        onCheckedChange = onWifiOnlyChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Aurora.Ink,
                            checkedTrackColor = Aurora.Teal,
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
                    manifest = manifest,
                    downloads = downloads,
                    storedBytes = storedByPack[pack.id] ?: 0L,
                    placeholder = placeholder,
                    episodeCountHint = if (pack.id == "podcasts") {
                        content.podcasts.size
                    } else {
                        null
                    },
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
                        onDelete = { onDeleteItem(record.itemId) },
                    )
                }
            }

            if (doneRecords.isEmpty() && activeRecords.isEmpty() && !placeholder) {
                EmptyMoment(
                    icon = Icons.Filled.CloudOff,
                    title = "Nothing downloaded yet",
                    body = "Download a pack above and it plays offline — " +
                        "on a flight, in a tunnel, anywhere. Deleting later " +
                        "never touches your progress.",
                    modifier = Modifier.fillMaxWidth(),
                )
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
                                Spacer(Modifier.height(2.dp))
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
                            GlassChip(text = "Delete") { onDeleteItem(record.itemId) }
                        }
                    }
                }
            }

            Text(
                text = "Streaming works before you download; downloaded items " +
                    "keep playing in airplane mode. Deleting a download frees " +
                    "its storage immediately and never deletes your progress.",
                style = MaterialTheme.typography.bodySmall,
                color = Aurora.TextMuted,
            )
        }
    }
}

@Composable
private fun PackRow(
    pack: ManifestPack,
    manifest: ContentManifest,
    downloads: Map<String, DownloadRecord>,
    storedBytes: Long,
    placeholder: Boolean,
    episodeCountHint: Int?,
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
                modifier = Modifier.size(56.dp),
                iconSize = 28.dp,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = packLabel(pack.id),
                    style = MaterialTheme.typography.titleLarge,
                    color = Aurora.TextPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = buildString {
                        append("$itemCount items")
                        if (manifestBytes > 0) {
                            append(" · ${DownloadLogic.formatBytes(manifestBytes)} to download")
                        } else {
                            append(" · size known after publish")
                        }
                        if (storedBytes > 0) {
                            append(" · ${DownloadLogic.formatBytes(storedBytes)} on phone")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                )
                if (doneCount > 0) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "$doneCount of ${pack.items.size} downloaded",
                        style = MaterialTheme.typography.bodySmall,
                        color = Aurora.Mint,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        when {
            placeholder -> Text(
                text = "Available after the library publish.",
                style = MaterialTheme.typography.bodySmall,
                color = Aurora.TextMuted,
            )
            allDone -> Text(
                text = "All downloaded · plays offline.",
                style = MaterialTheme.typography.bodySmall,
                color = Aurora.Mint,
            )
            pack.id == "podcasts" -> PrimaryCta(
                text = if (manifestBytes > 0) {
                    "Download all podcasts (${DownloadLogic.formatBytes(manifestBytes)})"
                } else {
                    "Download all podcasts"
                },
                onClick = onDownloadPack,
                modifier = Modifier.fillMaxWidth(),
            )
            else -> PrimaryCta(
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
        // Keep the manifest reference meaningful for future version display.
        if (!placeholder && manifest.manifestVersion > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Pack v${pack.version} · library v${manifest.manifestVersion}",
                style = MaterialTheme.typography.bodySmall,
                color = Aurora.TextMuted,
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
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
                color = Aurora.Teal,
                trackColor = Aurora.GlassBorder,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (DownloadLogic.canPause(record.state) && onPause != null) {
                GlassChip(text = "Pause", onClick = onPause)
            }
            if (DownloadLogic.canResume(record.state) && onResume != null) {
                GlassChip(
                    text = if (record.state == DownloadState.FAILED) "Retry" else "Resume",
                    selected = true,
                    onClick = onResume,
                )
            }
            if (DownloadLogic.canCancel(record.state)) {
                GlassChip(text = "Cancel", onClick = onCancel)
            }
            if (DownloadLogic.storedBytes(record) > 0 &&
                record.state != DownloadState.DOWNLOADING
            ) {
                GlassChip(text = "Delete", onClick = onDelete)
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
        DownloadState.PAUSED -> "Paused · $downloaded$total on phone"
        DownloadState.FAILED ->
            if (record.bytesDownloaded > 0) {
                "Failed · $downloaded$total kept for resume"
            } else {
                "Failed · tap Retry when the library is available"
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
