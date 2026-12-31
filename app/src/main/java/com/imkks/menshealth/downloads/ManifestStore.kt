package com.imkks.menshealth.downloads

import android.content.Context
import com.imkks.menshealth.content.ContentManifest
import com.imkks.menshealth.content.ManifestParser
import com.imkks.menshealth.content.ManifestUpdateLogic
import com.imkks.menshealth.domain.DownloadLogic
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Remote manifest auto-update (Cloudflare R2 `manifest.json`).
 *
 * Lifecycle: [loadBest] synchronously returns the cached remote manifest
 * when it still validates against the bundled one (sidecar sha256 checked
 * first, so a corrupted/tampered cache file is ignored), else the bundled
 * manifest — first paint and offline use never wait on the network.
 * [refreshIfStale] is then launched once per app launch: it fetches
 * `<pinned baseUrl>manifest.json` (ETag-conditional, size-capped, no
 * redirects) at most every [ManifestUpdateLogic.REFRESH_INTERVAL_MS],
 * validates the candidate with [ManifestUpdateLogic.validate] (version
 * monotonic, same-version content pinned, superset of packs/items, exact
 * size + sha256 per item, same origin), and atomically caches an accepted
 * manifest with its sha256 sidecar. Any failure — offline, HTTP error,
 * invalid candidate — keeps the current manifest untouched.
 *
 * Publishing rule this enforces: upload new/changed media objects first,
 * then a manifest with a bumped `manifestVersion` last (short cache TTL).
 * Changing item hashes without bumping the version is rejected on-device.
 */
object ManifestStore {

    data class RefreshResult(
        /** Manifest to use from now on (unchanged on any failure). */
        val manifest: ContentManifest,
        /** True when [manifest] differs from the one passed in. */
        val changed: Boolean,
        /** True when a network fetch was actually attempted. */
        val attempted: Boolean,
    )

    private const val CACHE_DIR = "manifest-cache"
    private const val MANIFEST_FILE = "manifest.json"
    private const val SHA_FILE = "manifest.json.sha256"
    private const val META_FILE = "meta.properties"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000

    private data class Meta(val lastAttemptMillis: Long = 0L, val etag: String = "")

    private fun cacheDir(context: Context): File =
        File(context.applicationContext.filesDir, CACHE_DIR)

    /**
     * Best manifest available without network: validated cache, else
     * [bundled]. A cache older than a newly shipped bundled manifest
     * (app update) is rejected by the same validation as a remote fetch.
     */
    fun loadBest(context: Context, bundled: ContentManifest): ContentManifest {
        val cached = readCache(context) ?: return bundled
        val decision = ManifestUpdateLogic.validate(cached, bundled, bundled.baseUrl)
        return (decision as? ManifestUpdateLogic.Decision.Accept)?.manifest ?: bundled
    }

    /**
     * Fetch + validate + cache the remote manifest when due. Safe to call
     * on every launch; returns immediately when the last attempt is fresh.
     * [current] is the manifest currently in use (from [loadBest]);
     * [bundled] pins the trusted origin. Never throws for network/parse
     * failures — the result simply carries [current] unchanged.
     */
    suspend fun refreshIfStale(
        context: Context,
        current: ContentManifest,
        bundled: ContentManifest,
        nowMillis: Long = System.currentTimeMillis(),
        force: Boolean = false,
    ): RefreshResult = withContext(Dispatchers.IO) {
        val meta = readMeta(context)
        if (!force && !ManifestUpdateLogic.shouldRefresh(meta.lastAttemptMillis, nowMillis)) {
            return@withContext RefreshResult(current, changed = false, attempted = false)
        }
        // Record the attempt up front so a failing/offline device does not
        // re-fetch on every launch within the interval.
        writeMeta(context, meta.copy(lastAttemptMillis = nowMillis))
        try {
            val url = ManifestUpdateLogic.resolveUrl(
                bundled.baseUrl,
                ManifestUpdateLogic.REMOTE_MANIFEST_PATH,
            ) ?: return@withContext RefreshResult(current, false, attempted = true)
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                if (meta.etag.isNotBlank()) setRequestProperty("If-None-Match", meta.etag)
            }
            try {
                when (val code = connection.responseCode) {
                    HttpURLConnection.HTTP_NOT_MODIFIED ->
                        RefreshResult(current, changed = false, attempted = true)
                    HttpURLConnection.HTTP_OK -> {
                        val bytes = readCapped(connection)
                        val candidate = ManifestParser.parse(
                            String(bytes, Charsets.UTF_8),
                        )
                        when (val decision = ManifestUpdateLogic.validate(
                            candidate, current, bundled.baseUrl,
                        )) {
                            is ManifestUpdateLogic.Decision.Accept -> {
                                writeCache(context, bytes)
                                writeMeta(
                                    context,
                                    Meta(nowMillis, connection.getHeaderField("ETag") ?: ""),
                                )
                                RefreshResult(decision.manifest, decision.changed, true)
                            }
                            is ManifestUpdateLogic.Decision.Reject ->
                                RefreshResult(current, changed = false, attempted = true)
                        }
                    }
                    else -> throw IOException("HTTP $code fetching manifest")
                }
            } finally {
                connection.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Offline / DNS / TLS / oversize: bundled-or-cached keeps serving.
            RefreshResult(current, changed = false, attempted = true)
        }
    }

    /** Read the body, refusing anything over the manifest size cap. */
    private fun readCapped(connection: HttpURLConnection): ByteArray {
        val declared = connection.contentLengthLong
        if (declared > ManifestUpdateLogic.MAX_MANIFEST_BYTES) {
            throw IOException("manifest too large: $declared bytes")
        }
        val out = java.io.ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                if (out.size() > ManifestUpdateLogic.MAX_MANIFEST_BYTES) {
                    throw IOException("manifest exceeds size cap")
                }
            }
        }
        return out.toByteArray()
    }

    private fun readCache(context: Context): ContentManifest? = try {
        val dir = cacheDir(context)
        val file = File(dir, MANIFEST_FILE)
        val shaFile = File(dir, SHA_FILE)
        if (!file.isFile || !shaFile.isFile) {
            null
        } else {
            val bytes = file.readBytes()
            val expectedSha = shaFile.readText().trim()
            if (bytes.size > ManifestUpdateLogic.MAX_MANIFEST_BYTES ||
                !DownloadLogic.sha256Matches(expectedSha, DownloadLogic.sha256Hex(bytes)) ||
                expectedSha.isBlank()
            ) {
                null
            } else {
                ManifestParser.parse(String(bytes, Charsets.UTF_8))
            }
        }
    } catch (e: Exception) {
        null
    }

    /** Atomic cache write: tmp files renamed over the live ones. */
    private fun writeCache(context: Context, bytes: ByteArray) {
        val dir = cacheDir(context).apply { mkdirs() }
        val tmp = File(dir, "$MANIFEST_FILE.tmp")
        tmp.writeBytes(bytes)
        val target = File(dir, MANIFEST_FILE)
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        File(dir, SHA_FILE).writeText(DownloadLogic.sha256Hex(bytes) + "\n")
    }

    private fun readMeta(context: Context): Meta = try {
        val file = File(cacheDir(context), META_FILE)
        if (!file.isFile) {
            Meta()
        } else {
            val props = file.readLines().mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
            }.toMap()
            Meta(
                lastAttemptMillis = props["lastAttemptMillis"]?.toLongOrNull() ?: 0L,
                etag = props["etag"] ?: "",
            )
        }
    } catch (e: Exception) {
        Meta()
    }

    private fun writeMeta(context: Context, meta: Meta) {
        try {
            val dir = cacheDir(context).apply { mkdirs() }
            // ETags contain quotes but never newlines; strip defensively.
            val etag = meta.etag.replace(Regex("[\\r\\n]"), "")
            File(dir, META_FILE).writeText(
                "lastAttemptMillis=${meta.lastAttemptMillis}\netag=$etag\n",
            )
        } catch (e: Exception) {
            // Meta is an optimisation; losing it only costs a re-fetch.
        }
    }
}
