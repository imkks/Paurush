package com.imkks.menshealth

import com.imkks.menshealth.content.ContentManifest
import com.imkks.menshealth.content.ManifestItem
import com.imkks.menshealth.content.ManifestPack
import com.imkks.menshealth.content.ManifestParser
import com.imkks.menshealth.content.ManifestUpdateLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Remote-manifest acceptance rules: a fetched manifest.json may only
 * replace the bundled/cached one when it is a validated, monotonic,
 * same-origin superset with exact size + sha256 per item.
 */
class ManifestUpdateLogicTest {

    private val base = "https://paurush-media.evertraillabs.in/"
    private val shaA = "a".repeat(64)
    private val shaB = "b".repeat(64)
    private val shaC = "c".repeat(64)

    private fun item(id: String, path: String, size: Long = 1_000L, sha: String = shaA) =
        ManifestItem(id = id, title = "Title $id", path = path, sizeBytes = size, sha256 = sha)

    private fun manifest(
        version: Int = 1,
        baseUrl: String = base,
        items: List<ManifestItem> = listOf(
            item("podcast-01", "podcasts/audio/ep1.mp3"),
            item("podcast-02", "podcasts/audio/ep2.mp3", sha = shaB),
        ),
        packVersion: Int = 1,
    ) = ContentManifest(
        manifestVersion = version,
        baseUrl = baseUrl,
        packs = listOf(ManifestPack(id = "podcasts", version = packVersion, items = items)),
    )

    private fun accept(candidate: ContentManifest, current: ContentManifest = manifest()) =
        ManifestUpdateLogic.validate(candidate, current, base)

    @Test
    fun `identical remote manifest is accepted unchanged`() {
        val decision = accept(manifest())
        assertTrue(decision is ManifestUpdateLogic.Decision.Accept)
        assertFalse((decision as ManifestUpdateLogic.Decision.Accept).changed)
    }

    @Test
    fun `newer superset manifest is accepted as changed`() {
        val candidate = manifest(
            version = 2,
            packVersion = 2,
            items = listOf(
                item("podcast-01", "podcasts/audio/ep1.mp3"),
                item("podcast-02", "podcasts/audio/ep2.mp3", sha = shaB),
                item("podcast-03", "podcasts/audio/ep3.mp3", sha = shaC),
            ),
        )
        val decision = accept(candidate)
        assertTrue(decision is ManifestUpdateLogic.Decision.Accept)
        assertTrue((decision as ManifestUpdateLogic.Decision.Accept).changed)
    }

    @Test
    fun `downgrade and same-version mutation are rejected`() {
        assertTrue(accept(manifest(version = 1), manifest(version = 2))
            is ManifestUpdateLogic.Decision.Reject)
        // Same version, different hash: publisher must bump the version.
        val mutated = manifest(
            items = listOf(
                item("podcast-01", "podcasts/audio/ep1.mp3", sha = shaC),
                item("podcast-02", "podcasts/audio/ep2.mp3", sha = shaB),
            ),
        )
        assertTrue(accept(mutated) is ManifestUpdateLogic.Decision.Reject)
        // Pack version downgrade under a newer manifestVersion.
        assertTrue(
            accept(manifest(version = 2, packVersion = 1), manifest(packVersion = 2))
                is ManifestUpdateLogic.Decision.Reject,
        )
    }

    @Test
    fun `origin move and placeholder base are rejected`() {
        assertTrue(accept(manifest(version = 2, baseUrl = "https://evil.example.com/"))
            is ManifestUpdateLogic.Decision.Reject)
        assertTrue(accept(manifest(version = 2, baseUrl = "http://paurush-media.evertraillabs.in/"))
            is ManifestUpdateLogic.Decision.Reject)
        assertTrue(accept(manifest(version = 2, baseUrl = "https://placeholder.invalid/"))
            is ManifestUpdateLogic.Decision.Reject)
        // Trailing-slash difference on the pinned origin is fine.
        assertTrue(accept(manifest(baseUrl = base.trimEnd('/')))
            is ManifestUpdateLogic.Decision.Accept)
    }

    @Test
    fun `removed pack or item is rejected`() {
        val shrunk = manifest(
            version = 2,
            items = listOf(item("podcast-01", "podcasts/audio/ep1.mp3")),
        )
        assertTrue(accept(shrunk) is ManifestUpdateLogic.Decision.Reject)
        val noPacks = ContentManifest(2, base, emptyList())
        assertTrue(accept(noPacks) is ManifestUpdateLogic.Decision.Reject)
    }

    @Test
    fun `items need exact size valid sha256 and safe path`() {
        fun candidateWith(bad: ManifestItem) = manifest(
            version = 2,
            items = listOf(
                item("podcast-01", "podcasts/audio/ep1.mp3"),
                item("podcast-02", "podcasts/audio/ep2.mp3", sha = shaB),
                bad,
            ),
        )
        val badItems = listOf(
            item("podcast-03", "podcasts/audio/ep3.mp3", size = 0),
            item("podcast-03", "podcasts/audio/ep3.mp3", sha = ""),
            item("podcast-03", "podcasts/audio/ep3.mp3", sha = "abc123"),
            item("podcast-03", "../escape.mp3", sha = shaC),
            item("podcast-03", "/absolute.mp3", sha = shaC),
            item("podcast-03", "podcasts//ep3.mp3", sha = shaC),
            item("podcast-01", "podcasts/audio/other.mp3", sha = shaC), // duplicate id
            item("podcast-03", "podcasts/audio/ep1.mp3", sha = shaC), // duplicate path
        )
        for (bad in badItems) {
            assertTrue(
                "expected reject for $bad",
                accept(candidateWith(bad)) is ManifestUpdateLogic.Decision.Reject,
            )
        }
    }

    @Test
    fun `parsed live-shaped manifest validates and resolves item urls`() {
        val json = """
            {"manifestVersion":1,"baseUrl":"$base","packs":[{"id":"podcasts","version":1,"items":[
              {"id":"podcast-01","title":"Welcome","path":"podcasts/audio/ep1.mp3",
               "sizeBytes":1456004,"sha256":"$shaA"},
              {"id":"podcast-02","title":"Two","path":"podcasts/audio/ep2.mp3",
               "sizeBytes":4338251,"sha256":"$shaB"}]}]}
        """.trimIndent()
        val parsed = ManifestParser.parse(json)
        // Identical to the trusted current manifest: accepted, unchanged.
        // (Different sizes under the same version would be rejected —
        // covered by the same-version mutation test above.)
        assertTrue(
            ManifestUpdateLogic.validate(parsed, parsed, base)
                is ManifestUpdateLogic.Decision.Accept,
        )
        assertEquals(
            base + "podcasts/audio/ep1.mp3",
            ManifestUpdateLogic.itemUrl(parsed, "podcast-01"),
        )
        assertNull(ManifestUpdateLogic.itemUrl(parsed, "podcast-99"))
        assertNull(ManifestUpdateLogic.resolveUrl(base, "../escape.mp3"))
        assertNull(ManifestUpdateLogic.resolveUrl("https://placeholder.invalid/", "a.mp3"))
        assertEquals(
            base + "manifest.json",
            ManifestUpdateLogic.resolveUrl(base.trimEnd('/'), "manifest.json"),
        )
    }

    @Test
    fun `refresh is due when never attempted or stale`() {
        val now = 1_000_000_000L
        assertTrue(ManifestUpdateLogic.shouldRefresh(0L, now))
        assertFalse(ManifestUpdateLogic.shouldRefresh(now - 1_000L, now))
        assertTrue(
            ManifestUpdateLogic.shouldRefresh(
                now - ManifestUpdateLogic.REFRESH_INTERVAL_MS, now,
            ),
        )
        assertTrue(ManifestUpdateLogic.shouldRefresh(now + 1_000L, now)) // clock skew
    }
}
