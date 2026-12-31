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
     * A baseUrl is unusable when it is blank, not https, has no host, or
     * points at a reserved placeholder host (`.invalid`, RFC 2606).
     * Downloads/streaming against it must fail honestly and immediately —
     * never spin, never fake progress. The bundled manifest points at the
     * live Cloudflare R2 origin, so this is now a guard against a bad
     * remote manifest, not the normal state.
     */
    fun isPlaceholderBaseUrl(baseUrl: String): Boolean {
        val trimmed = baseUrl.trim()
        if (trimmed.isBlank()) return true
        val uri = try {
            java.net.URI(trimmed)
        } catch (e: Exception) {
            return true
        }
        if (uri.scheme?.lowercase() != "https") return true
        val host = uri.host?.lowercase() ?: return true
        return host == "invalid" || host.endsWith(".invalid")
    }

    /**
     * A manifest-relative path is safe to join under filesDir/downloads
     * and under the baseUrl only when it cannot escape either: no leading
     * slash, scheme, backslash, empty/dot/dot-dot segment, query or
     * fragment. Remote manifests are validated with this before any item
     * is downloaded or streamed.
     */
    fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path != path.trim()) return false
        if (path.startsWith("/") || path.contains('\\')) return false
        if (path.contains('?') || path.contains('#') || path.contains(':')) return false
        return path.split('/').all { it.isNotEmpty() && it != "." && it != ".." }
    }

    /** True for a 64-char hex sha256 (either case). */
    fun isValidSha256(sha256: String): Boolean =
        sha256.trim().let { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' } }

    // -----------------------------------------------------------------------
    // Range-resume decision (pure; the HTTP shell is ContentDownloader)
    // -----------------------------------------------------------------------

    enum class ResumeAction {
        /** 206 starting exactly at the partial size: append the body. */
        APPEND,

        /** 200 (Range ignored): discard the partial, write from zero. */
        RESTART,

        /** 416 with a partial already at the manifest size: verify it. */
        COMPLETE,

        /** Anything else: fail, keep the partial for a later resume. */
        FAIL,
    }

    /**
     * Decide what a transfer response means for a `.part` of
     * [existingBytes] against a manifest size of [totalBytes].
     * [contentRange] is the raw `Content-Range` header, if any. A 206
     * whose range does not start exactly at [existingBytes] (or whose
     * total disagrees with the manifest) must never be appended — that
     * would silently corrupt the file and only fail at sha256 time.
     */
    fun resumeAction(
        existingBytes: Long,
        totalBytes: Long,
        httpCode: Int,
        contentRange: String?,
    ): ResumeAction = when (httpCode) {
        200 -> ResumeAction.RESTART
        206 -> {
            val range = parseContentRange(contentRange)
            when {
                range == null -> ResumeAction.FAIL
                range.first != existingBytes -> ResumeAction.FAIL
                totalBytes > 0 && range.second != null && range.second != totalBytes ->
                    ResumeAction.FAIL
                else -> ResumeAction.APPEND
            }
        }
        416 ->
            if (totalBytes > 0 && existingBytes == totalBytes) ResumeAction.COMPLETE
            else ResumeAction.FAIL
        else -> ResumeAction.FAIL
    }

    /**
     * Parse a Content-Range header ("bytes start-end/total", total may
     * be a star) into (start, total-or-null); null when malformed. The
     * 416 star-range form parses to (-1, total).
     */
    fun parseContentRange(header: String?): Pair<Long, Long?>? {
        val value = header?.trim() ?: return null
        // 416 form: "bytes */<total>" (no dash, no start).
        Regex("""bytes \*/(\d+)""").matchEntire(value)?.let { star ->
            return -1L to (star.groupValues[1].toLongOrNull() ?: return null)
        }
        val match = Regex("""bytes (\d+)-(\d+)/(\d+|\*)""").matchEntire(value)
            ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val total = if (match.groupValues[3] == "*") null
            else match.groupValues[3].toLongOrNull() ?: return null
        return start to total
    }

    /**
     * Strict finished-download check: exact manifest size AND a valid,
     * matching sha256. Unlike [verifyFile] (blank hash = legacy skip),
     * a blank/invalid expected hash fails here — every item in the live
     * manifest carries both, and remote manifests are rejected without
     * them, so a finished file must prove both before it is renamed
     * into place and offered for offline playback.
     */
    fun verifyDownloaded(
        actualBytes: Long,
        expectedBytes: Long,
        expectedSha256: String,
        actualSha256: String,
    ): Boolean =
        expectedBytes > 0 && actualBytes == expectedBytes &&
            isValidSha256(expectedSha256) &&
            expectedSha256.trim().equals(actualSha256.trim(), ignoreCase = true)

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
