package com.imkks.menshealth

import com.imkks.menshealth.content.ArticleItem
import com.imkks.menshealth.content.PodcastItem
import com.imkks.menshealth.domain.LibraryItemState
import com.imkks.menshealth.domain.LibraryLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Curriculum paths, progress, search/filter, saved and resume logic. */
class LibraryLogicTest {

    private fun podcast(id: String, title: String, category: String) =
        PodcastItem(id, title, category, durationSec = 600, sizeMb = 10.0, audioPath = "", coverPath = "")

    private fun article(id: String, title: String, category: String, minutes: Int) =
        ArticleItem(id, title, category, readMinutes = minutes, coverPath = "")

    private fun state(
        id: String,
        type: String = LibraryLogic.TYPE_PODCAST,
        saved: Boolean = false,
        progress: Float = 0f,
        completed: Boolean = false,
        day: Long = 0,
    ) = LibraryItemState(id, type, saved, progress, positionSec = 0, completed, day)

    private val podcasts = listOf(
        podcast("podcast-01", "Welcome", "Pelvic Health"),
        podcast("podcast-02", "Testosterone Basics", "Performance and Sex"),
        podcast("podcast-03", "Blood Flow", "Pelvic Health"),
        podcast("podcast-04", "Sleep and Sex", "Performance and Sex"),
    )

    private val articles = listOf(
        article("article-1", "Long Sexual Health Piece", "Sexual Health & Performance", 15),
        article("article-2", "Pelvic Floor at 40", "Pelvic Floor Health", 6),
        article("article-3", "Short Sexual Health Piece", "Sexual Health & Performance", 5),
        article("article-4", "Athletes and Pelvic Floor", "Pelvic Floor Health", 6),
        article("article-5", "Prostate Basics", "Prostate & Recovery", 14),
    )

    // --- Curriculum paths -------------------------------------------------

    @Test
    fun `listen path puts pelvic health first in episode order`() {
        val path = LibraryLogic.listenPath(podcasts, size = 3)
        assertEquals("Control path", path.title)
        assertEquals(listOf("podcast-01", "podcast-03", "podcast-02"), path.itemIds)
    }

    @Test
    fun `read path orders by category priority then shortest read`() {
        val path = LibraryLogic.readPath(articles)
        assertEquals(
            listOf("article-4", "article-2", "article-3", "article-1", "article-5"),
            path.itemIds,
        )
    }

    @Test
    fun `curriculum progress counts completed and near-complete only`() {
        val path = LibraryLogic.listenPath(podcasts) // all 4
        val states = mapOf(
            "podcast-01" to state("podcast-01", completed = true),
            "podcast-03" to state("podcast-03", progress = 0.96f),
            "podcast-02" to state("podcast-02", progress = 0.5f),
            // podcast-04 untouched
        )
        val progress = LibraryLogic.pathProgress(path, states)
        assertEquals(2, progress.done)
        assertEquals(4, progress.total)
        assertEquals(0.5f, progress.fraction, 0.001f)
        assertFalse(progress.isComplete)
        assertEquals(0.5f, LibraryLogic.progressFraction(path.itemIds, states), 0.001f)
    }

    @Test
    fun `next in path skips finished items and wraps`() {
        val path = LibraryLogic.listenPath(podcasts)
        val states = mapOf(
            "podcast-01" to state("podcast-01", completed = true),
            "podcast-03" to state("podcast-03", progress = 0.2f),
        )
        assertEquals("podcast-03", LibraryLogic.nextInPath(path, null, states))
        assertEquals("podcast-02", LibraryLogic.nextInPath(path, "podcast-03", states))
        // From the last item, wraps past the finished first item.
        assertEquals("podcast-03", LibraryLogic.nextInPath(path, "podcast-04", states))
        val allDone = path.itemIds.associateWith { state(it, completed = true) }
        assertNull(LibraryLogic.nextInPath(path, null, allDone))
    }

    // --- Search / filter --------------------------------------------------

    @Test
    fun `search matches title and category case-insensitively`() {
        assertEquals(
            listOf("podcast-03"),
            LibraryLogic.filterPodcasts(podcasts, "blood", null).map { it.id },
        )
        assertEquals(
            listOf("podcast-01", "podcast-03"),
            LibraryLogic.filterPodcasts(podcasts, "PELVIC", null).map { it.id },
        )
        assertEquals(4, LibraryLogic.filterPodcasts(podcasts, "  ", null).size)
        assertTrue(LibraryLogic.filterPodcasts(podcasts, "zzz", null).isEmpty())
    }

    @Test
    fun `category filter combines with search`() {
        assertEquals(
            listOf("article-3"),
            LibraryLogic.filterArticles(articles, "short", "Sexual Health & Performance")
                .map { it.id },
        )
        assertEquals(
            listOf("Pelvic Health", "Performance and Sex"),
            LibraryLogic.categories(podcasts.map { it.category }),
        )
    }

    // --- Saved / resume ---------------------------------------------------

    @Test
    fun `saved items are most recently touched first`() {
        val states = mapOf(
            "podcast-01" to state("podcast-01", saved = true, day = 10),
            "podcast-03" to state("podcast-03", saved = true, day = 12),
            "podcast-02" to state("podcast-02", saved = false, day = 13),
        )
        assertEquals(setOf("podcast-01", "podcast-03"), LibraryLogic.savedIds(states))
        val saved = LibraryLogic.savedItems(podcasts, states, { it.id }, { it.title })
        assertEquals(listOf("podcast-03", "podcast-01"), saved.map { it.id })
    }

    @Test
    fun `toggling saved preserves progress`() {
        val existing = state("article-2", LibraryLogic.TYPE_ARTICLE, progress = 0.4f, day = 3)
        val saved = LibraryLogic.toggledSaved(existing, "article-2", LibraryLogic.TYPE_ARTICLE, 9)
        assertTrue(saved.saved)
        assertEquals(0.4f, saved.progress, 0.001f)
        assertEquals(9L, saved.updatedEpochDay)
        val unsaved = LibraryLogic.toggledSaved(saved, "article-2", LibraryLogic.TYPE_ARTICLE, 10)
        assertFalse(unsaved.saved)
        val fresh = LibraryLogic.toggledSaved(null, "guide-01", LibraryLogic.TYPE_GUIDE, 10)
        assertTrue(fresh.saved)
        assertEquals(0f, fresh.progress, 0.001f)
    }

    @Test
    fun `resume picks the most recent unfinished item`() {
        val states = mapOf(
            "podcast-01" to state("podcast-01", progress = 0.3f, day = 5),
            "podcast-02" to state("podcast-02", progress = 0.6f, day = 8),
            "podcast-03" to state("podcast-03", progress = 0.99f, day = 9), // finished
            "podcast-04" to state("podcast-04", progress = 0f, day = 9),    // not started
        )
        assertEquals("podcast-02", LibraryLogic.resumePodcast(podcasts, states)?.id)
        assertNull(LibraryLogic.resumePodcast(podcasts, emptyMap()))
    }

    @Test
    fun `progress reporting is throttled and monotonic`() {
        assertFalse(LibraryLogic.shouldReportProgress(0.50f, 0.54f))
        assertTrue(LibraryLogic.shouldReportProgress(0.50f, 0.56f))
        assertTrue(LibraryLogic.shouldReportProgress(0.97f, 0.995f))
        assertEquals(0.8f, LibraryLogic.mergedProgress(0.8f, 0.2f), 0.001f)
        assertEquals(1f, LibraryLogic.mergedProgress(0.8f, 1.4f), 0.001f)
    }
}
