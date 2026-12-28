package com.imkks.menshealth.content

import com.imkks.menshealth.domain.DownloadLogic

/**
 * Pure rules for accepting a remotely fetched manifest.json (Cloudflare R2)
 * over the bundled/cached one. No Android types: unit-tested on the JVM
 * (ManifestUpdateLogicTest). The effectful fetch/cache shell is
 * downloads/ManifestStore.kt.
 *
 * Trust model: the remote manifest is fetched from the *bundled* baseUrl
 * (pinned in the APK) and may only describe content on that same baseUrl.
 * A candidate that tries to move downloads/streaming to another origin,
 * downgrade the version, drop existing packs/items, or ship an item
 * without an exact size + sha256 is rejected and the current manifest
 * (cached, else bundled) keeps serving — offline behaviour never depends
 * on this fetch succeeding.
 */
object ManifestUpdateLogic {

    /** Remote manifest location, relative to the pinned baseUrl. */
    const val REMOTE_MANIFEST_PATH = "manifest.json"

    /** Hard cap on a fetched manifest; the live one is ~7 KB. */
    const val MAX_MANIFEST_BYTES = 1_048_576

    /** Re-check the remote manifest at most this often (launch trigger). */
    const val REFRESH_INTERVAL_MS = 6L * 60L * 60L * 1000L

    sealed interface Decision {
        /** Candidate is valid and may replace [current]. */
        data class Accept(val manifest: ContentManifest, val changed: Boolean) : Decision

        /** Candidate is invalid/stale; keep the current manifest. */
        data class Reject(val reason: String) : Decision
    }

    /** True when a launch-time refresh is due (never fetched, or stale). */
    fun shouldRefresh(lastAttemptMillis: Long, nowMillis: Long): Boolean =
        lastAttemptMillis <= 0L ||
            nowMillis < lastAttemptMillis || // clock moved backwards: re-check
            nowMillis - lastAttemptMillis >= REFRESH_INTERVAL_MS

    /**
     * Validate [candidate] against [current] (the best manifest already
     * trusted: cached remote, else bundled) and the pinned
     * [trustedBaseUrl] from the APK. Version rules: a lower
     * manifestVersion is a downgrade and is rejected; the same version
     * must carry identical content (publishers bump the version to change
     * anything, so a silent same-version mutation is rejected); a higher
     * version must be a superset of the current packs/items so a truncated
     * or rolled-back publish cannot strand downloaded episodes.
     */
    fun validate(
        candidate: ContentManifest,
        current: ContentManifest,
        trustedBaseUrl: String,
    ): Decision {
        fun reject(reason: String) = Decision.Reject(reason)

        if (candidate.manifestVersion < 1) return reject("manifestVersion < 1")
        if (candidate.manifestVersion < current.manifestVersion) {
            return reject(
                "downgrade v${candidate.manifestVersion} < v${current.manifestVersion}",
            )
        }
        if (DownloadLogic.isPlaceholderBaseUrl(candidate.baseUrl)) {
            return reject("baseUrl is blank, non-https or a placeholder host")
        }
        if (normalizedBaseUrl(candidate.baseUrl) != normalizedBaseUrl(trustedBaseUrl)) {
            return reject("baseUrl differs from the pinned origin")
        }
        if (candidate.packs.isEmpty()) return reject("no packs")

        val packIds = mutableSetOf<String>()
        val itemIds = mutableSetOf<String>()
        val itemPaths = mutableSetOf<String>()
        for (pack in candidate.packs) {
            if (pack.id.isBlank()) return reject("blank pack id")
            if (!packIds.add(pack.id)) return reject("duplicate pack id ${pack.id}")
            if (pack.version < 1) return reject("pack ${pack.id} version < 1")
            if (pack.items.isEmpty()) return reject("pack ${pack.id} has no items")
            val currentPack = current.packs.firstOrNull { it.id == pack.id }
            if (currentPack != null && pack.version < currentPack.version) {
                return reject("pack ${pack.id} version downgrade")
            }
            for (item in pack.items) {
                if (item.id.isBlank() || item.title.isBlank()) {
                    return reject("blank item id/title in pack ${pack.id}")
                }
                if (!itemIds.add(item.id)) return reject("duplicate item id ${item.id}")
                if (!DownloadLogic.isSafeRelativePath(item.path)) {
                    return reject("unsafe item path ${item.path}")
                }
                if (!itemPaths.add(item.path)) return reject("duplicate item path ${item.path}")
                if (item.sizeBytes <= 0L) return reject("item ${item.id} sizeBytes <= 0")
                if (!DownloadLogic.isValidSha256(item.sha256)) {
                    return reject("item ${item.id} sha256 is not 64 hex chars")
                }
            }
        }
        // Superset rule: nothing already trusted may disappear.
        for (currentPack in current.packs) {
            val candidatePack = candidate.packs.firstOrNull { it.id == currentPack.id }
                ?: return reject("pack ${currentPack.id} removed")
            val candidateItemIds = candidatePack.items.mapTo(mutableSetOf()) { it.id }
            val removed = currentPack.items.map { it.id }.filter { it !in candidateItemIds }
            if (removed.isNotEmpty()) return reject("items removed: $removed")
        }

        val changed = !sameContent(candidate, current)
        if (candidate.manifestVersion == current.manifestVersion && changed) {
            return reject("same manifestVersion with different content; bump the version")
        }
        return Decision.Accept(candidate, changed)
    }

    /** Content equality ignoring pack/item ordering and baseUrl slash. */
    fun sameContent(a: ContentManifest, b: ContentManifest): Boolean {
        if (a.manifestVersion != b.manifestVersion) return false
        if (normalizedBaseUrl(a.baseUrl) != normalizedBaseUrl(b.baseUrl)) return false
        fun fingerprint(m: ContentManifest): Map<String, Pair<Int, Map<String, ManifestItem>>> =
            m.packs.associate { pack ->
                pack.id to (pack.version to pack.items.associateBy { it.id })
            }
        return fingerprint(a) == fingerprint(b)
    }

    /** Canonical baseUrl: trimmed, exactly one trailing slash. */
    fun normalizedBaseUrl(baseUrl: String): String =
        baseUrl.trim().trimEnd('/') + "/"

    /**
     * Absolute URL for a manifest-relative [path], or null when the base
     * is a placeholder or the path is unsafe. Used for both downloads and
     * podcast streaming so the two can never resolve different files.
     */
    fun resolveUrl(baseUrl: String, path: String): String? {
        if (DownloadLogic.isPlaceholderBaseUrl(baseUrl)) return null
        if (!DownloadLogic.isSafeRelativePath(path)) return null
        return normalizedBaseUrl(baseUrl) + path.trimStart('/')
    }

    /** Stream/download URL for [itemId] in [manifest], or null if absent. */
    fun itemUrl(manifest: ContentManifest, itemId: String): String? {
        val item = manifest.packs.firstNotNullOfOrNull { pack ->
            pack.items.firstOrNull { it.id == itemId }
        } ?: return null
        return resolveUrl(manifest.baseUrl, item.path)
    }
}
