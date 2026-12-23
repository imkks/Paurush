package com.imkks.menshealth.domain

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * Pure download rules: state machine, storage accounting, Wi-Fi gate,
 * byte formatting and sha256 verification. No Android types, so every rule
 * here is unit-tested on the JVM (DownloadLogicTest). The effectful shell
 * (HTTP, files, Room) lives in downloads/ContentDownloader.kt.
 */
object DownloadLogic {

    // -----------------------------------------------------------------------
    // State machine
    //
    //   QUEUED ──► DOWNLOADING ──► DONE
    //      │            │  ▲          ▲
    //      │            ▼  │ resume   │ (verified rename)
    //      │          PAUSED ─────────┘ (via DOWNLOADING)
    //      ▼            │
    //   CANCELLED ◄─────┘        FAILED ──► QUEUED (retry)
    //
    // DONE is terminal for downloading; removing a finished file is a
    // delete (record removed), not a state transition.
    // -----------------------------------------------------------------------

    /** A queued or actively transferring item can be paused (.part kept). */
    fun canPause(state: DownloadState): Boolean =
        state == DownloadState.QUEUED || state == DownloadState.DOWNLOADING

    /** Paused, failed or cancelled items can (re)start; resume uses Range. */
    fun canResume(state: DownloadState): Boolean =
        state == DownloadState.PAUSED ||
            state == DownloadState.FAILED ||
            state == DownloadState.CANCELLED

    /** Anything not finished can be cancelled; DONE must be deleted instead. */
    fun canCancel(state: DownloadState): Boolean =
        state != DownloadState.DONE && state != DownloadState.CANCELLED

    /** Only a verified, finished file counts as playable/downloaded. */
    fun isDownloaded(state: DownloadState): Boolean = state == DownloadState.DONE

    /** True while bytes may still arrive (used for "active downloads" UI). */
    fun isActive(state: DownloadState): Boolean =
        state == DownloadState.QUEUED || state == DownloadState.DOWNLOADING

    /**
     * Legal next states, or empty for terminal DONE. The downloader only
     * ever writes transitions listed here; UI buttons derive from
     * canPause/canResume/canCancel above.
     */
    fun allowedTransitions(from: DownloadState): Set<DownloadState> = when (from) {
        DownloadState.QUEUED -> setOf(
            DownloadState.DOWNLOADING, DownloadState.PAUSED,
            DownloadState.FAILED, DownloadState.CANCELLED,
        )
        DownloadState.DOWNLOADING -> setOf(
            DownloadState.PAUSED, DownloadState.DONE,
            DownloadState.FAILED, DownloadState.CANCELLED,
        )
        DownloadState.PAUSED -> setOf(
            DownloadState.QUEUED, DownloadState.DOWNLOADING,
            DownloadState.CANCELLED,
        )
        DownloadState.FAILED -> setOf(
            DownloadState.QUEUED, DownloadState.DOWNLOADING,
            DownloadState.CANCELLED,
        )
        DownloadState.CANCELLED -> setOf(
            DownloadState.QUEUED, DownloadState.DOWNLOADING,
        )
        DownloadState.DONE -> emptySet()
    }

    fun canTransition(from: DownloadState, to: DownloadState): Boolean =
        to in allowedTransitions(from)

    // -----------------------------------------------------------------------
    // Progress + storage accounting (real bytes only, never manifest hopes)
    // -----------------------------------------------------------------------

    /** 0f..1f, or null when the total is unknown (sizeBytes 0 placeholder). */
    fun progressFraction(record: DownloadRecord): Float? {
        if (record.state == DownloadState.DONE) return 1f
        if (record.totalBytes <= 0L) return null
        return (record.bytesDownloaded.toFloat() / record.totalBytes.toFloat())
            .coerceIn(0f, 1f)
    }

    /**
     * Bytes actually on disk for [record]: finished size for DONE, partial
     * bytes for in-flight/paused/failed (the .part file is real storage),
     * zero for queued/cancelled (cancel deletes the partial).
     */
    fun storedBytes(record: DownloadRecord): Long = when (record.state) {
        DownloadState.DONE -> maxOf(record.bytesDownloaded, record.totalBytes)
            .coerceAtLeast(0L)
        DownloadState.DOWNLOADING, DownloadState.PAUSED, DownloadState.FAILED ->
            record.bytesDownloaded.coerceAtLeast(0L)
        DownloadState.QUEUED, DownloadState.CANCELLED -> 0L
    }

    /** Total real bytes across all records. */
    fun totalStoredBytes(records: Collection<DownloadRecord>): Long =
        records.sumOf { storedBytes(it) }

    /** Real bytes per pack id (only packs with >0 stored bytes appear). */
    fun storedBytesByPack(records: Collection<DownloadRecord>): Map<String, Long> =
        records.groupBy { it.packId }
            .mapValues { (_, packRecords) -> packRecords.sumOf { storedBytes(it) } }
            .filterValues { it > 0L }

    /** Count of verified-finished items, optionally within one pack. */
    fun downloadedCount(records: Collection<DownloadRecord>, packId: String? = null): Int =
        records.count {
            it.state == DownloadState.DONE && (packId == null || it.packId == packId)
        }

    // -----------------------------------------------------------------------
    // Wi-Fi gate
    // -----------------------------------------------------------------------

    enum class WifiGate { ALLOW, BLOCKED_NOT_WIFI, BLOCKED_OFFLINE }

    /**
     * Decide whether a download may start/continue.
     * Offline always blocks. With [wifiOnly] on, only an unmetered Wi-Fi
     * (or ethernet) connection allows the transfer; mobile data blocks.
     * [onWifi] must mean "active network is Wi-Fi/ethernet and unmetered" —
     * the Android shell computes it from NetworkCapabilities.
     */
    fun wifiGate(wifiOnly: Boolean, online: Boolean, onWifi: Boolean): WifiGate = when {
        !online -> WifiGate.BLOCKED_OFFLINE
        wifiOnly && !onWifi -> WifiGate.BLOCKED_NOT_WIFI
        else -> WifiGate.ALLOW
    }

    fun canDownloadNow(wifiOnly: Boolean, online: Boolean, onWifi: Boolean): Boolean =
        wifiGate(wifiOnly, online, onWifi) == WifiGate.ALLOW

    // -----------------------------------------------------------------------
    // Placeholder guard
    // -----------------------------------------------------------------------

    /**
     * The bundled manifest points at example.invalid until the Cloudflare
     * publish (plan §6.4). Downloads against it must fail honestly and
     * immediately — never spin, never fake progress.
     */
    fun isPlaceholderBaseUrl(baseUrl: String): Boolean =
        baseUrl.isBlank() || baseUrl.contains("example.invalid")

    // -----------------------------------------------------------------------
    // Formatting
    // -----------------------------------------------------------------------

    /**
     * Human bytes, decimal (MB = 1,000,000) to match manifest sizes and the
     * Stitch storage hero: 0 B, 512 B, 7.3 MB, 412 MB, 1.2 GB.
     * Unknown/negative renders as "—" so the UI never invents a size.
     */
    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "—"
        if (bytes < 1_000L) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = -1
        while (value >= 1_000.0 && unit < units.lastIndex) {
            value /= 1_000.0
            unit++
        }
        val formatted = if (value >= 100.0) {
            String.format(Locale.US, "%.0f", value)
        } else {
            String.format(Locale.US, "%.1f", value)
        }
        return "$formatted ${units[unit]}"
    }

    // -----------------------------------------------------------------------
    // sha256 verification (pure JVM)
    // -----------------------------------------------------------------------

    /** Lowercase hex sha256 of [bytes]. */
    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    /** Streaming lowercase hex sha256; does not close [input]. */
    fun sha256Hex(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read > 0) digest.update(buffer, 0, read)
        }
        return digest.digest().toHex()
    }

    /** Lowercase hex sha256 of a file's contents. */
    fun sha256Hex(file: File): String = file.inputStream().use { sha256Hex(it) }

    /**
     * True when [expectedSha256] is blank (placeholder manifest — nothing to
     * verify against yet) or matches [actualSha256] case-insensitively.
     * A non-blank mismatch is always false: the file must be rejected.
     */
    fun sha256Matches(expectedSha256: String, actualSha256: String): Boolean {
        val expected = expectedSha256.trim()
        if (expected.isEmpty()) return true
        return expected.equals(actualSha256.trim(), ignoreCase = true)
    }

    /** Verify a downloaded file against the manifest hash (blank = skip). */
    fun verifyFile(file: File, expectedSha256: String): Boolean {
        if (expectedSha256.isBlank()) return true
        if (!file.isFile) return false
        return sha256Matches(expectedSha256, sha256Hex(file))
    }

    private fun ByteArray.toHex(): String {
        val sb = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            sb.append("0123456789abcdef"[v ushr 4])
            sb.append("0123456789abcdef"[v and 0x0F])
        }
        return sb.toString()
    }
}
