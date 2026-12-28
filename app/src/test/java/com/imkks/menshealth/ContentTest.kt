package com.imkks.menshealth

import com.imkks.menshealth.content.ManifestParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ManifestParser is pure Kotlin, so these run as local JVM tests.
 * (ContentSeed uses org.json and is exercised on-device instead.)
 */
class ContentTest {

    @Test
    fun `parses a full manifest with packs and items`() {
        val manifest = ManifestParser.parse(
            """
            {
              "manifestVersion": 1,
              "baseUrl": "https://cdn.example.com/mens-health/v1/",
              "packs": [
                { "id": "podcasts", "version": 1, "items": [
                  { "id": "podcast-01", "title": "Welcome",
                    "path": "podcasts/audio/better-man-episode1.mp3",
                    "sizeBytes": 7300000, "sha256": "abc123" },
                  { "id": "podcast-02", "title": "Testosterone: What It Actually Does",
                    "path": "podcasts/audio/better-man-episode2.mp3",
                    "sizeBytes": 21700000, "sha256": "def456" }
                ]},
                { "id": "covers", "version": 3, "items": [] }
              ]
            }
            """.trimIndent(),
        )
        assertEquals(1, manifest.manifestVersion)
        assertEquals("https://cdn.example.com/mens-health/v1/", manifest.baseUrl)
        assertFalse(manifest.isPlaceholder)
        assertEquals(2, manifest.packs.size)
        val podcasts = manifest.packs[0]
        assertEquals("podcasts", podcasts.id)
        assertEquals(2, podcasts.items.size)
        assertEquals("podcasts/audio/better-man-episode1.mp3", podcasts.items[0].path)
        assertEquals(7_300_000L, podcasts.items[0].sizeBytes)
        assertEquals("abc123", podcasts.items[0].sha256)
        assertEquals(3, manifest.packs[1].version)
        assertTrue(manifest.packs[1].items.isEmpty())
    }

    @Test
    fun `parses a placeholder-shaped manifest tolerantly`() {
        // _comment is ignored, a reserved .invalid baseUrl is flagged as
        // placeholder, and empty sha256 / zero sizes parse as-is (remote
        // validation rejects such items; the parser itself stays tolerant).
        val manifest = ManifestParser.parse(
            """
            {
              "_comment": "PLACEHOLDER replace with Cloudflare base URL",
              "manifestVersion": 1,
              "baseUrl": "https://placeholder.invalid/mens-health/v1/",
              "packs": [
                { "id": "podcasts", "version": 1, "items": [
                  { "id": "podcast-01", "title": "Welcome to The Better Man Podcast",
                    "path": "podcasts/audio/better-man-episode1.mp3",
                    "sizeBytes": 7300000, "sha256": "" }
                ]},
                { "id": "fitness-videos", "version": 1, "items": [
                  { "id": "fitness-id3-s2-1", "title": "Single Leg Stretch",
                    "path": "fitness-videos/id3-s2-1.mp4",
                    "sizeBytes": 0, "sha256": "" }
                ]},
                { "id": "covers", "version": 1, "items": [
                  { "id": "podcast-01-cover", "title": "Welcome",
                    "path": "podcasts/covers/podcast-cover.webp",
                    "sizeBytes": 0, "sha256": "" }
                ]}
              ]
            }
            """.trimIndent(),
        )
        assertTrue(manifest.isPlaceholder)
        assertEquals(listOf("podcasts", "fitness-videos", "covers"), manifest.packs.map { it.id })
        assertEquals("", manifest.packs[0].items[0].sha256)
        assertEquals(0L, manifest.packs[1].items[0].sizeBytes)
    }

    @Test
    fun `tolerates escapes, unicode and missing fields`() {
        val manifest = ManifestParser.parse(
            """{"manifestVersion":2,"baseUrl":"https://x/","packs":[
                 {"id":"p","items":[{"id":"a","title":"Men’s \"Health\" — café",
                                     "path":"a/b.mp3"}]}]}""",
        )
        assertEquals(2, manifest.manifestVersion)
        val pack = manifest.packs.single()
        assertEquals(0, pack.version) // missing version defaults to 0
        val item = pack.items.single()
        assertEquals("Men’s \"Health\" — café", item.title)
        assertEquals(0L, item.sizeBytes)
        assertEquals("", item.sha256)
    }

    @Test
    fun `empty or malformed input yields an empty manifest, not a crash`() {
        for (bad in listOf("", "not json", "[]", "{}")) {
            val manifest = ManifestParser.parse(bad)
            assertTrue(manifest.packs.isEmpty())
        }
    }
}
