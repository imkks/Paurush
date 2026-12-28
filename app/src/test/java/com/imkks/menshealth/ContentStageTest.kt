package com.imkks.menshealth

import com.imkks.menshealth.content.ArticleItem
import com.imkks.menshealth.content.ChallengeItem
import com.imkks.menshealth.content.ContentData
import com.imkks.menshealth.content.ContentStage
import com.imkks.menshealth.content.PodcastItem
import com.imkks.menshealth.domain.CalculatorSeed
import com.imkks.menshealth.domain.breathPatternById
import com.imkks.menshealth.domain.visibleBreathPatterns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Staged rollout: stage 1 visible, 2/3 later, 0 disabled but kept. */
class ContentStageTest {

    @Test
    fun `only stage 1 is visible at launch`() {
        assertEquals(1, ContentStage.CURRENT_STAGE)
        assertTrue(ContentStage.isVisible(1))
        assertFalse(ContentStage.isVisible(0))
        assertFalse(ContentStage.isVisible(2))
        assertFalse(ContentStage.isVisible(3))
    }

    @Test
    fun `visible lists filter stages and pin starter podcasts first`() {
        fun podcast(id: String, stage: Int, pinned: Boolean = false) = PodcastItem(
            id, id, "cat", 60, 1.0, "a.mp3", "c.webp", stage, pinned,
        )
        fun article(id: String, stage: Int) =
            ArticleItem(id, id, "cat", 2, "c.webp", stage)
        val data = ContentData(
            podcasts = listOf(
                podcast("later", 2), podcast("plain", 1),
                podcast("starter", 1, pinned = true), podcast("off", 0),
            ),
            articles = listOf(article("pillar", 1), article("deep", 3)),
            challenges = listOf(
                ChallengeItem("c1", "Sleep", 7, "", stage = 1),
                ChallengeItem("c0", "Shame", 7, "", stage = 0),
            ),
            knowledge = emptyList(),
            tips = emptyList(),
            programs = emptyList(),
            guides = listOf(article("guide", 0)),
        )
        assertEquals(listOf("starter", "plain"), data.visiblePodcasts.map { it.id })
        assertEquals(listOf("pillar"), data.visibleArticles.map { it.id })
        assertEquals(listOf("c1"), data.visibleChallenges.map { it.id })
        assertTrue(data.visibleGuides.isEmpty())
        // Full catalogue retained: saved/detail lookups never break.
        assertEquals(4, data.podcasts.size)
        assertEquals(1, data.guides.size)
    }

    @Test
    fun `calculators parse stage and expose launch set only`() {
        val file = listOf(
            File("src/main/assets/calculators.json"),
            File("app/src/main/assets/calculators.json"),
        ).first { it.isFile }
        val bundle = CalculatorSeed.parse(file.readText())
        assertEquals(9, bundle.calculators.size)
        assertEquals(
            setOf(
                "pelvic-floor-strength-test", "kegel-hold-time",
                "pelvic-floor-training-readiness", "erectile-function-score",
            ),
            bundle.visibleCalculators.map { it.slug }.toSet(),
        )
        assertEquals(2, bundle.bySlug("premature-ejaculation-screen")?.stage)
        assertEquals(0, bundle.bySlug("sperm-quality-estimator")?.stage)
        assertEquals(0, bundle.bySlug("testosterone-level-estimator")?.stage)
    }

    @Test
    fun `breathing picker shows stage 1 patterns and defaults to one`() {
        assertEquals(
            listOf("kegel-4-8", "diaphragm"),
            visibleBreathPatterns.map { it.id },
        )
        assertEquals("kegel-4-8", breathPatternById(null).id)
        // Later-stage patterns stay routable by id (no crash).
        assertEquals("4-7-8", breathPatternById("4-7-8").id)
    }
}
