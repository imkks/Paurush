package com.imkks.menshealth.downloads

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.imkks.menshealth.content.ContentManifest
import com.imkks.menshealth.content.ManifestItem
import com.imkks.menshealth.content.ManifestPack
import com.imkks.menshealth.content.ManifestUpdateLogic
import com.imkks.menshealth.data.AppRepository
import com.imkks.menshealth.domain.DownloadLogic
import com.imkks.menshealth.domain.DownloadRecord
import com.imkks.menshealth.domain.DownloadState
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Manifest download manager (plan §6.3): per-item and per-pack downloads
 * from the Cloudflare base URL into filesDir/downloads/<relativePath>,
 * with Range resume, pause/cancel, sha256 verification and a Wi-Fi-only
 * gate. Progress is persisted to Room via [AppRepository] (throttled), so
 * the downloads UI is a pure observer of repository.downloads.
 *
 * The manifest is read through [manifestProvider] at each enqueue, so a
 * remote-manifest refresh (ManifestStore) takes effect without recreating
 * the downloader or orphaning in-flight jobs; a transfer already running
 * keeps the manifest snapshot it started with. Items without an exact
 * size + sha256, or with an unsafe path, are refused (recorded FAILED,
 * no network attempt) — the live R2 manifest always carries both.
 * At most [MAX_CONCURRENT] transfers run at once; the rest stay QUEUED.
 *
 * Limitation (documented, deliberate): no WorkManager dependency, so
 * transfers run on this class's coroutine scope while the process lives.
 * If Android kills the process mid-download the .part file and the last
 * persisted record survive; the item shows DOWNLOADING/PAUSED with its
 * real byte count and Resume continues via Range. Add WorkManager later
 * if background completion becomes a requirement.
 *
 * Threading: all public functions are safe to call from the main thread;
 * network/file work runs on Dispatchers.IO.
 */
class ContentDownloader(
    context: Context,
    private val repository: AppRepository,
    private val manifestProvider: () -> ContentManifest,
    /** Live profile flag, read at each start/continue decision. */
    private val wifiOnly: () -> Boolean = { true },
) {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = mutableMapOf<String, Job>()
    private val transferPermits = Semaphore(MAX_CONCURRENT)

    /**
     * Items whose transfer was just paused/cancelled/deleted. A cancelled
     * job may still have a progress write in flight; suppressing its saves
     * stops that write resurrecting a PAUSED/CANCELLED/deleted record.
     * Cleared when the item is enqueued again.
     */
    private val suppressed = mutableSetOf<String>()

    private fun suppress(itemId: String) = synchronized(suppressed) { suppressed.add(itemId) }
    private fun isSuppressed(itemId: String): Boolean =
        synchronized(suppressed) { itemId in suppressed }

    /**
     * Absolute file a finished download lives at (may not exist yet).
     * Unsafe relative paths (traversal, absolute, scheme) resolve to a
     * sentinel inside the downloads dir instead of escaping it, so a
     * hostile/corrupt manifest or record can never make delete/rename
     * touch files outside filesDir/downloads.
     */
    fun localFile(relativePath: String): File {
        val root = File(appContext.filesDir, DOWNLOADS_DIR)
        if (!DownloadLogic.isSafeRelativePath(relativePath)) {
            return File(root, INVALID_PATH_FILE)
        }
        val file = File(root, relativePath)
        val rootPath = root.canonicalPath
        return if (file.canonicalPath.startsWith(rootPath + File.separator)) {
            file
        } else {
            File(root, INVALID_PATH_FILE)
        }
    }

    /**
     * Queue [item] for download (or resume its .part). Returns false without
     * starting anything when the manifest baseUrl is unusable or the item
     * lacks an exact size/sha256/safe path — the item is recorded FAILED so
     * the UI can explain — or when the item is already downloading. A
     * Wi-Fi-gate block records PAUSED with the bytes already on disk, ready
     * to resume when Wi-Fi returns.
     */
    fun enqueue(item: ManifestItem, packId: String): Boolean {
        synchronized(jobs) {
            if (jobs[item.id]?.isActive == true) return false
        }
        val manifest = manifestProvider()
        if (manifest.isPlaceholder ||
            item.sizeBytes <= 0L ||
            !DownloadLogic.isValidSha256(item.sha256) ||
            !DownloadLogic.isSafeRelativePath(item.path)
        ) {
            scope.launch {
                repository.saveDownload(
                    record(item, packId, DownloadState.FAILED, bytes = partialBytes(item.path)),
                )
            }
            return false
        }
        synchronized(suppressed) { suppressed.remove(item.id) }
        val job = scope.launch { download(item, packId) }
        synchronized(jobs) { jobs[item.id] = job }
        job.invokeOnCompletion {
            synchronized(jobs) { if (jobs[item.id] === job) jobs.remove(item.id) }
        }
        return true
    }

    /** Enqueue every item in [pack] that is not already finished. */
    fun downloadPack(pack: ManifestPack) {
        for (item in pack.items) enqueue(item, pack.id)
    }

    /**
     * Pause: stop the transfer, keep the .part file and persist PAUSED with
     * the real bytes on disk. [item]/[packId] identify the record to write
     * when no job is running (e.g. queued in a previous process).
     */
    fun pause(item: ManifestItem, packId: String) {
        suppress(item.id)
        val job = synchronized(jobs) { jobs.remove(item.id) }
        job?.cancel()
        scope.launch {
            repository.saveDownload(
                record(item, packId, DownloadState.PAUSED, bytes = partialBytes(item.path)),
            )
        }
    }

    /** Resume (or retry) an item; identical to [enqueue], Range continues. */
    fun resume(item: ManifestItem, packId: String): Boolean = enqueue(item, packId)

    /**
     * Cancel: stop the transfer, delete the .part file and persist
     * CANCELLED with zero bytes. Needs the item to know its paths; the
     * record is kept so the UI can offer Download again.
     */
    fun cancel(item: ManifestItem, packId: String) {
        suppress(item.id)
        val job = synchronized(jobs) { jobs.remove(item.id) }
        job?.cancel()
        scope.launch {
            partFile(item.path).delete()
            repository.saveDownload(record(item, packId, DownloadState.CANCELLED, bytes = 0))
        }
    }

    /**
     * Delete a finished (or partial) download: remove files and the record.
     * Takes the persisted [DownloadRecord] so paths come from storage, not
     * from a possibly-changed manifest.
     */
    fun delete(record: DownloadRecord) {
        suppress(record.itemId)
        val job = synchronized(jobs) { jobs.remove(record.itemId) }
        job?.cancel()
        scope.launch {
            localFile(record.relativePath).delete()
            partFile(record.relativePath).delete()
            repository.deleteDownload(record.itemId)
        }
    }

    /**
     * Stop all transfers (records keep their last persisted state).
     * Used before reset-all: every in-flight item is suppressed first so
     * a late progress write cannot resurrect a record after the wipe.
     * Enqueueing an item again clears its suppression.
     */
    fun shutdown() {
        val running = synchronized(jobs) {
            val copy = jobs.entries.map { it.key to it.value }
            jobs.clear()
            copy
        }
        running.forEach { (itemId, job) ->
            suppress(itemId)
            job.cancel()
        }
    }

    // -----------------------------------------------------------------------

    private fun partFile(relativePath: String): File =
        File(localFile(relativePath).path + PART_SUFFIX)

    private fun partialBytes(relativePath: String): Long =
        partFile(relativePath).let { if (it.isFile) it.length() else 0L }

    private fun record(
        item: ManifestItem,
        packId: String,
        state: DownloadState,
        bytes: Long,
        localPath: String = "",
    ): DownloadRecord = DownloadRecord(
        itemId = item.id,
        packId = packId,
        relativePath = item.path,
        state = state,
        bytesDownloaded = bytes,
        totalBytes = item.sizeBytes,
        localPath = localPath,
        sha256 = item.sha256,
        updatedAtMillis = System.currentTimeMillis(),
    )

    private suspend fun download(item: ManifestItem, packId: String) {
        // Snapshot: a manifest refresh mid-transfer must not move the goalposts.
        val manifest = manifestProvider()
        if (localFile(item.path).length() != item.sizeBytes) {
            repository.saveDownload(
                record(item, packId, DownloadState.QUEUED, bytes = partialBytes(item.path)),
            )
        }
        transferPermits.withPermit { downloadLocked(item, packId, manifest) }
    }

    private suspend fun downloadLocked(
        item: ManifestItem,
        packId: String,
        manifest: ContentManifest,
    ) {
        val target = localFile(item.path)
        val part = partFile(item.path)

        // Already finished and verified in a previous run: just re-record.
        if (target.isFile && target.length() == item.sizeBytes &&
            withContext(Dispatchers.IO) { DownloadLogic.verifyFile(target, item.sha256) }
        ) {
            repository.saveDownload(
                record(item, packId, DownloadState.DONE, target.length(), target.path),
            )
            return
        }

        if (!passesWifiGate()) {
            repository.saveDownload(
                record(item, packId, DownloadState.PAUSED, bytes = partialBytes(item.path)),
            )
            return
        }

        repository.saveDownload(
            record(item, packId, DownloadState.DOWNLOADING, bytes = partialBytes(item.path)),
        )

        try {
            val downloaded = transfer(manifest, item, part) { bytesSoFar ->
                if (!isSuppressed(item.id)) {
                    repository.saveDownload(
                        record(item, packId, DownloadState.DOWNLOADING, bytes = bytesSoFar),
                    )
                }
            }

            // Verify exact size + sha256 before the file becomes visible
            // under its real name; a mismatch deletes the partial so a
            // corrupt resume can never be retried into a "done" file.
            if (!DownloadLogic.verifyDownloaded(
                    actualBytes = downloaded,
                    expectedBytes = item.sizeBytes,
                    expectedSha256 = item.sha256,
                    actualSha256 = if (part.isFile) DownloadLogic.sha256Hex(part) else "",
                )
            ) {
                part.delete()
                repository.saveDownload(
                    record(item, packId, DownloadState.FAILED, bytes = 0),
                )
                return
            }

            target.parentFile?.mkdirs()
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                // Cross-filesystem fallback (shouldn't happen under filesDir).
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            if (!isSuppressed(item.id)) {
                repository.saveDownload(
                    record(item, packId, DownloadState.DONE, downloaded, target.path),
                )
            }
        } catch (e: CancellationException) {
            // Pause/cancel/delete already persisted their state; keep .part
            // exactly as-is for a later Range resume.
            throw e
        } catch (e: Exception) {
            // Network/IO failure: keep the .part so Resume can continue.
            if (!isSuppressed(item.id)) {
                repository.saveDownload(
                    record(item, packId, DownloadState.FAILED, bytes = partialBytes(item.path)),
                )
            }
        }
    }

    /**
     * Stream baseUrl+path into [part], resuming with a Range header when a
     * partial exists. If the server ignores Range (200 instead of 206) the
     * partial is discarded and the transfer restarts from zero — appending
     * a full body to a partial would corrupt the file. Returns total bytes
     * in the finished .part. [onProgress] is throttled to ~2 writes/sec.
     */
    private suspend fun transfer(
        manifest: ContentManifest,
        item: ManifestItem,
        part: File,
        onProgress: suspend (Long) -> Unit,
    ): Long {
        part.parentFile?.mkdirs()
        var existing = if (part.isFile) part.length() else 0L
        if (existing > item.sizeBytes) {
            // Stale/oversized partial can never verify; restart clean.
            part.delete()
            existing = 0L
        } else if (existing == item.sizeBytes && existing > 0L) {
            // Already whole (e.g. process died before verify): let the
            // size+sha256 check in downloadLocked judge it, no network.
            return existing
        }
        val url = URL(
            ManifestUpdateLogic.resolveUrl(manifest.baseUrl, item.path)
                ?: throw IOException("unusable manifest URL for ${item.path}"),
        )
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
        }
        try {
            val code = connection.responseCode
            when (DownloadLogic.resumeAction(
                existingBytes = existing,
                totalBytes = item.sizeBytes,
                httpCode = code,
                contentRange = connection.getHeaderField("Content-Range"),
            )) {
                DownloadLogic.ResumeAction.APPEND -> Unit // resume accepted
                DownloadLogic.ResumeAction.RESTART -> existing = 0L // Range ignored
                DownloadLogic.ResumeAction.COMPLETE -> return existing
                DownloadLogic.ResumeAction.FAIL ->
                    throw IOException("HTTP $code for ${item.path}")
            }
            var total = existing
            var lastPersistedAt = 0L
            connection.inputStream.use { input ->
                FileOutputStream(part, existing > 0).use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        output.write(buffer, 0, read)
                        total += read
                        if (total > item.sizeBytes) {
                            throw IOException(
                                "download exceeds manifest size for ${item.path}",
                            )
                        }
                        val now = System.currentTimeMillis()
                        if (now - lastPersistedAt >= PROGRESS_THROTTLE_MS) {
                            lastPersistedAt = now
                            onProgress(total)
                        }
                    }
                    output.flush()
                }
            }
            onProgress(total)
            return total
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Wi-Fi gate via ConnectivityManager: online = active network has
     * INTERNET capability; onWifi = Wi-Fi/ethernet transport and unmetered.
     * Decision itself is pure (DownloadLogic.wifiGate).
     */
    private fun passesWifiGate(): Boolean {
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? ConnectivityManager ?: return !wifiOnly()
        val network = manager.activeNetwork
        val caps = network?.let { manager.getNetworkCapabilities(it) }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val onWifi = caps != null &&
            (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return DownloadLogic.canDownloadNow(
            wifiOnly = wifiOnly(),
            online = online,
            onWifi = onWifi,
        )
    }

    private companion object {
        const val DOWNLOADS_DIR = "downloads"
        const val PART_SUFFIX = ".part"
        const val BUFFER_BYTES = 64 * 1024
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 30_000
        const val PROGRESS_THROTTLE_MS = 500L
        const val MAX_CONCURRENT = 2
        const val INVALID_PATH_FILE = ".invalid-path"
    }
}
