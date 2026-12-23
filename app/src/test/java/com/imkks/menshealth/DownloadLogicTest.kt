package com.imkks.menshealth

import com.imkks.menshealth.domain.DownloadLogic
import com.imkks.menshealth.domain.DownloadRecord
import com.imkks.menshealth.domain.DownloadState
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** DownloadLogic is pure JVM, so these run as local unit tests. */
class DownloadLogicTest {

    private fun record(
        itemId: String = "podcast-01",
        packId: String = "podcasts",
        state: DownloadState = DownloadState.QUEUED,
        bytesDownloaded: Long = 0,
        totalBytes: Long = 0,
    ) = DownloadRecord(
        itemId = itemId,
        packId = packId,
        relativePath = "podcasts/audio/ep1.mp3",
        state = state,
        bytesDownloaded = bytesDownloaded,
        totalBytes = totalBytes,
    )

    // -- State machine -------------------------------------------------------

    @Test
    fun `pause resume cancel availability per state`() {
        assertTrue(DownloadLogic.canPause(DownloadState.QUEUED))
        assertTrue(DownloadLogic.canPause(DownloadState.DOWNLOADING))
        assertFalse(DownloadLogic.canPause(DownloadState.PAUSED))
        assertFalse(DownloadLogic.canPause(DownloadState.DONE))
        assertFalse(DownloadLogic.canPause(DownloadState.FAILED))
        assertFalse(DownloadLogic.canPause(DownloadState.CANCELLED))

        assertTrue(DownloadLogic.canResume(DownloadState.PAUSED))
        assertTrue(DownloadLogic.canResume(DownloadState.FAILED))
        assertTrue(DownloadLogic.canResume(DownloadState.CANCELLED))
        assertFalse(DownloadLogic.canResume(DownloadState.QUEUED))
        assertFalse(DownloadLogic.canResume(DownloadState.DOWNLOADING))
        assertFalse(DownloadLogic.canResume(DownloadState.DONE))

        assertTrue(DownloadLogic.canCancel(DownloadState.QUEUED))
        assertTrue(DownloadLogic.canCancel(DownloadState.DOWNLOADING))
        assertTrue(DownloadLogic.canCancel(DownloadState.PAUSED))
        assertTrue(DownloadLogic.canCancel(DownloadState.FAILED))
        assertFalse(DownloadLogic.canCancel(DownloadState.DONE))
        assertFalse(DownloadLogic.canCancel(DownloadState.CANCELLED))
    }

    @Test
    fun `transitions follow the documented machine`() {
        assertTrue(DownloadLogic.canTransition(DownloadState.QUEUED, DownloadState.DOWNLOADING))
        assertTrue(DownloadLogic.canTransition(DownloadState.DOWNLOADING, DownloadState.PAUSED))
        assertTrue(DownloadLogic.canTransition(DownloadState.PAUSED, DownloadState.DOWNLOADING))
        assertTrue(DownloadLogic.canTransition(DownloadState.DOWNLOADING, DownloadState.DONE))
        assertTrue(DownloadLogic.canTransition(DownloadState.DOWNLOADING, DownloadState.FAILED))
        assertTrue(DownloadLogic.canTransition(DownloadState.FAILED, DownloadState.QUEUED))
        assertTrue(DownloadLogic.canTransition(DownloadState.CANCELLED, DownloadState.QUEUED))

        // No skipping verification, no resurrecting a finished file.
        assertFalse(DownloadLogic.canTransition(DownloadState.QUEUED, DownloadState.DONE))
        assertFalse(DownloadLogic.canTransition(DownloadState.PAUSED, DownloadState.DONE))
        assertFalse(DownloadLogic.canTransition(DownloadState.DONE, DownloadState.DOWNLOADING))
        assertFalse(DownloadLogic.canTransition(DownloadState.DONE, DownloadState.CANCELLED))
        assertTrue(DownloadLogic.allowedTransitions(DownloadState.DONE).isEmpty())
    }

    @Test
    fun `downloaded and active classification`() {
        assertTrue(DownloadLogic.isDownloaded(DownloadState.DONE))
        assertFalse(DownloadLogic.isDownloaded(DownloadState.PAUSED))
        assertTrue(DownloadLogic.isActive(DownloadState.QUEUED))
        assertTrue(DownloadLogic.isActive(DownloadState.DOWNLOADING))
        assertFalse(DownloadLogic.isActive(DownloadState.PAUSED))
        assertFalse(DownloadLogic.isActive(DownloadState.DONE))
    }

    // -- Progress + storage --------------------------------------------------

    @Test
    fun `progress fraction handles unknown totals and done`() {
        assertNull(DownloadLogic.progressFraction(record(totalBytes = 0)))
        assertEquals(
            0.5f,
            DownloadLogic.progressFraction(
                record(state = DownloadState.DOWNLOADING, bytesDownloaded = 50, totalBytes = 100),
            )!!,
            0.0001f,
        )
        assertEquals(
            1f,
            DownloadLogic.progressFraction(
                record(state = DownloadState.DONE, bytesDownloaded = 0, totalBytes = 0),
            )!!,
            0.0001f,
        )
        // Over-reporting clamps instead of exceeding 100%.
        assertEquals(
            1f,
            DownloadLogic.progressFraction(
                record(state = DownloadState.DOWNLOADING, bytesDownloaded = 150, totalBytes = 100),
            )!!,
            0.0001f,
        )
    }

    @Test
    fun `stored bytes count real bytes only`() {
        assertEquals(
            7_300_000L,
            DownloadLogic.storedBytes(
                record(state = DownloadState.DONE, bytesDownloaded = 7_300_000, totalBytes = 7_300_000),
            ),
        )
        // DONE with only the manifest total recorded still counts the file.
        assertEquals(
            7_300_000L,
            DownloadLogic.storedBytes(record(state = DownloadState.DONE, totalBytes = 7_300_000)),
        )
        // Partials are real storage while paused/downloading/failed.
        assertEquals(
            1_000L,
            DownloadLogic.storedBytes(
                record(state = DownloadState.PAUSED, bytesDownloaded = 1_000, totalBytes = 7_300_000),
            ),
        )
        assertEquals(
            1_000L,
            DownloadLogic.storedBytes(
                record(state = DownloadState.FAILED, bytesDownloaded = 1_000, totalBytes = 7_300_000),
            ),
        )
        // Queued/cancelled hold nothing (cancel deletes the .part).
        assertEquals(0L, DownloadLogic.storedBytes(record(state = DownloadState.QUEUED)))
        assertEquals(
            0L,
            DownloadLogic.storedBytes(
                record(state = DownloadState.CANCELLED, bytesDownloaded = 1_000),
            ),
        )
    }

    @Test
    fun `storage totals by pack`() {
        val records = listOf(
            record("podcast-01", "podcasts", DownloadState.DONE, 7_300_000, 7_300_000),
            record("podcast-02", "podcasts", DownloadState.PAUSED, 700_000, 21_700_000),
            record("fitness-id17-1", "fitness-videos", DownloadState.DONE, 5_000_000, 5_000_000),
            record("podcast-01-cover", "covers", DownloadState.QUEUED, 0, 0),
        )
        assertEquals(13_000_000L, DownloadLogic.totalStoredBytes(records))
        assertEquals(
            mapOf("podcasts" to 8_000_000L, "fitness-videos" to 5_000_000L),
            DownloadLogic.storedBytesByPack(records),
        )
        assertEquals(2, DownloadLogic.downloadedCount(records))
        assertEquals(1, DownloadLogic.downloadedCount(records, "podcasts"))
        assertEquals(0, DownloadLogic.downloadedCount(records, "covers"))
        assertEquals(0L, DownloadLogic.totalStoredBytes(emptyList()))
        assertTrue(DownloadLogic.storedBytesByPack(emptyList()).isEmpty())
    }

    // -- Wi-Fi gate + placeholder guard --------------------------------------

    @Test
    fun `wifi gate decisions`() {
        assertEquals(
            DownloadLogic.WifiGate.ALLOW,
            DownloadLogic.wifiGate(wifiOnly = true, online = true, onWifi = true),
        )
        assertEquals(
            DownloadLogic.WifiGate.BLOCKED_NOT_WIFI,
            DownloadLogic.wifiGate(wifiOnly = true, online = true, onWifi = false),
        )
        assertEquals(
            DownloadLogic.WifiGate.ALLOW,
            DownloadLogic.wifiGate(wifiOnly = false, online = true, onWifi = false),
        )
        assertEquals(
            DownloadLogic.WifiGate.BLOCKED_OFFLINE,
            DownloadLogic.wifiGate(wifiOnly = false, online = false, onWifi = false),
        )
        assertEquals(
            DownloadLogic.WifiGate.BLOCKED_OFFLINE,
            DownloadLogic.wifiGate(wifiOnly = true, online = false, onWifi = true),
        )
        assertTrue(DownloadLogic.canDownloadNow(wifiOnly = false, online = true, onWifi = false))
        assertFalse(DownloadLogic.canDownloadNow(wifiOnly = true, online = true, onWifi = false))
    }

    @Test
    fun `placeholder base url detection`() {
        assertTrue(DownloadLogic.isPlaceholderBaseUrl("https://example.invalid/mens-health/v1/"))
        assertTrue(DownloadLogic.isPlaceholderBaseUrl(""))
        assertTrue(DownloadLogic.isPlaceholderBaseUrl("   "))
        assertFalse(DownloadLogic.isPlaceholderBaseUrl("https://cdn.example.com/mens-health/v1/"))
    }

    // -- Formatting ----------------------------------------------------------

    @Test
    fun `format bytes decimal units`() {
        assertEquals("0 B", DownloadLogic.formatBytes(0))
        assertEquals("512 B", DownloadLogic.formatBytes(512))
        assertEquals("999 B", DownloadLogic.formatBytes(999))
        assertEquals("1.0 KB", DownloadLogic.formatBytes(1_000))
        assertEquals("7.3 MB", DownloadLogic.formatBytes(7_300_000))
        assertEquals("21.7 MB", DownloadLogic.formatBytes(21_700_000))
        assertEquals("412 MB", DownloadLogic.formatBytes(412_000_000))
        assertEquals("1.2 GB", DownloadLogic.formatBytes(1_200_000_000))
        assertEquals("—", DownloadLogic.formatBytes(-1))
    }

    // -- sha256 --------------------------------------------------------------

    @Test
    fun `sha256 known vectors`() {
        // Well-known vectors: "" and "abc".
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            DownloadLogic.sha256Hex(ByteArray(0)),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            DownloadLogic.sha256Hex("abc".toByteArray(Charsets.UTF_8)),
        )
        assertEquals(
            DownloadLogic.sha256Hex("abc".toByteArray(Charsets.UTF_8)),
            DownloadLogic.sha256Hex(ByteArrayInputStream("abc".toByteArray(Charsets.UTF_8))),
        )
    }

    @Test
    fun `sha256 match rules and file verification`() {
        val abcHash = DownloadLogic.sha256Hex("abc".toByteArray(Charsets.UTF_8))
        assertTrue(DownloadLogic.sha256Matches(abcHash, abcHash))
        assertTrue(DownloadLogic.sha256Matches(abcHash.uppercase(), abcHash))
        assertFalse(DownloadLogic.sha256Matches(abcHash, "0".repeat(64)))
        // Blank expected = placeholder manifest, nothing to verify against.
        assertTrue(DownloadLogic.sha256Matches("", abcHash))
        assertTrue(DownloadLogic.sha256Matches("   ", "anything"))

        val file = File.createTempFile("download-logic-test", ".bin")
        try {
            file.writeBytes("abc".toByteArray(Charsets.UTF_8))
            assertEquals(abcHash, DownloadLogic.sha256Hex(file))
            assertTrue(DownloadLogic.verifyFile(file, abcHash))
            assertTrue(DownloadLogic.verifyFile(file, ""))
            assertFalse(DownloadLogic.verifyFile(file, "0".repeat(64)))
            assertFalse(DownloadLogic.verifyFile(File(file.parent, "does-not-exist.bin"), abcHash))
            assertTrue(DownloadLogic.verifyFile(File(file.parent, "does-not-exist.bin"), ""))
        } finally {
            file.delete()
        }
    }
}
