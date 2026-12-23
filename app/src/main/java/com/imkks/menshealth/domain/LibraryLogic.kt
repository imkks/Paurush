package com.imkks.menshealth.domain

import com.imkks.menshealth.content.ArticleItem
import com.imkks.menshealth.content.PodcastItem
import com.imkks.menshealth.content.TipItem
import kotlin.math.abs

/** An ordered curriculum path through library items (seed ids). */
data class CurriculumPath(
    val id: String,
    val title: String,
    val itemIds: List<String>,
)

data class PathProgress(val done: Int, val total: Int) {
    val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total.toFloat()
    val isComplete: Boolean get() = total > 0 && done >= total
}

/**
 * Pure library logic: curriculum paths, progress, search/filter, saved
 * and resume selection. No Android types, so it is unit-tested directly
 * (LibraryLogicTest). All state comes from the real
 * [LibraryItemState] map persisted by the repository — nothing here
 * invents counts or progress.
 */
object LibraryLogic {

    /** At/above this read/listen fraction an item counts as finished. */
    const val COMPLETE_THRESHOLD = 0.95f

    const val TYPE_PODCAST = "podcast"
    const val TYPE_ARTICLE = "article"
    const val TYPE_GUIDE = "guide"

    // ------------------------------------------------------------------
    // Curriculum paths (habit design: "x of y through a path", not a dump)
    //
    // Listen "Control path" (8): Pelvic Health episodes first (the core
    // skill), then Performance and Sex, each in seed/episode order —
    // so the welcome + pelvic-health foundations come before the
    // performance catalogue. Deterministic for a given seed.
    //
    // Read "Understand your body" (12): category priority Pelvic Floor
    // Health -> Sexual Health & Performance -> Men's Health & Fitness ->
    // Science & Research -> Relationships & Intimacy -> Prostate &
    // Recovery; within a category shortest read first (early wins),
    // title as tie-break. Unknown categories sort last, by name.
    // ------------------------------------------------------------------

    private val listenCategoryPriority = listOf("Pelvic Health", "Performance and Sex")

    private val readCategoryPriority = listOf(
        "Pelvic Floor Health",
        "Sexual Health & Performance",
        "Men's Health & Fitness",
        "Science & Research",
        "Relationships & Intimacy",
        "Prostate & Recovery",
    )

    fun listenPath(podcasts: List<PodcastItem>, size: Int = 8): CurriculumPath {
        val ordered = podcasts.withIndex()
            .sortedWith(
                compareBy(
                    { listenCategoryPriority.indexOf(it.value.category).let { i -> if (i < 0) Int.MAX_VALUE else i } },
                    { it.index },
                ),
            )
            .map { it.value.id }
        return CurriculumPath("listen-control", "Control path", ordered.take(size))
    }

    fun readPath(articles: List<ArticleItem>, size: Int = 12): CurriculumPath {
        val ordered = articles.sortedWith(
            compareBy<ArticleItem>(
                { readCategoryPriority.indexOf(it.category).let { i -> if (i < 0) Int.MAX_VALUE else i } },
                { it.category },
                { it.readMinutes },
                { it.title.lowercase() },
            ),
        ).map { it.id }
        return CurriculumPath("read-body", "Understand your body", ordered.take(size))
    }

    // ------------------------------------------------------------------
    // Goal tuning (onboarding promise: goal tunes tips + reading path)
    //
    // Ordering only — nothing is hidden or locked by goal. Tips are
    // ranked by keyword matches in title (weight 3) and body (weight
    // 1), ties by day number. Paths rank by goal-specific category
    // priority, with a capped title-keyword bonus that can reorder
    // within a category but never jump one. GENERAL keeps the original
    // foundational ordering exactly (no keywords, original category
    // priorities), so the default experience is unchanged.
    // ------------------------------------------------------------------

    private val goalKeywords: Map<Goal, List<String>> = mapOf(
        Goal.CONTROL to listOf(
            "premature", "ejaculation", "control", "delay", "lasting",
        ),
        Goal.FIRMNESS to listOf(
            "erection", "erectile", "firmness", "firm", "blood flow",
            "testosterone", "hardness",
        ),
        Goal.STAMINA to listOf(
            "stamina", "endurance", "lasting", "performance", "energy",
            "fatigue",
        ),
        Goal.URINARY to listOf(
            "urinary", "bladder", "incontinence", "prostate", "urine",
            "leakage", "continence",
        ),
        Goal.GENERAL to emptyList(),
    )

    private val goalReadCategoryPriority: Map<Goal, List<String>> = mapOf(
        Goal.CONTROL to listOf(
            "Pelvic Floor Health", "Sexual Health & Performance",
            "Science & Research", "Men's Health & Fitness",
            "Relationships & Intimacy", "Prostate & Recovery",
        ),
        Goal.FIRMNESS to listOf(
            "Sexual Health & Performance", "Men's Health & Fitness",
            "Pelvic Floor Health", "Science & Research",
            "Relationships & Intimacy", "Prostate & Recovery",
        ),
        Goal.STAMINA to listOf(
            "Sexual Health & Performance", "Pelvic Floor Health",
            "Men's Health & Fitness", "Science & Research",
            "Relationships & Intimacy", "Prostate & Recovery",
        ),
        Goal.URINARY to listOf(
            "Prostate & Recovery", "Pelvic Floor Health",
            "Science & Research", "Men's Health & Fitness",
            "Sexual Health & Performance", "Relationships & Intimacy",
        ),
        Goal.GENERAL to readCategoryPriority,
    )

    private val goalListenCategoryPriority: Map<Goal, List<String>> = mapOf(
        // Performance goals hear Performance and Sex first; control,
        // urinary and general goals build the pelvic foundation first.
        Goal.FIRMNESS to listOf("Performance and Sex", "Pelvic Health"),
        Goal.STAMINA to listOf("Performance and Sex", "Pelvic Health"),
        Goal.CONTROL to listenCategoryPriority,
        Goal.URINARY to listenCategoryPriority,
        Goal.GENERAL to listenCategoryPriority,
    )

    /** Title-keyword bonus, capped so it never crosses a category gap. */
    private fun titleKeywordBonus(goal: Goal, title: String): Int {
        val lower = title.lowercase()
        val matches = goalKeywords[goal].orEmpty().count { it in lower }
        return minOf(9, matches * 3)
    }

    private fun categoryScore(priority: List<String>, category: String): Int {
        val index = priority.indexOf(category)
        return if (index < 0) 0 else (priority.size - index) * 10
    }

    data class GoalRankedTip(
        val tip: TipItem,
        val score: Int,
        val matchedKeywords: List<String>,
    )

    /** All tips ranked for [goal] (most relevant first, day order on ties). */
    fun rankedTips(goal: Goal, tips: List<TipItem>): List<GoalRankedTip> {
        val keywords = goalKeywords[goal].orEmpty()
        return tips.map { tip ->
            val title = tip.title.lowercase()
            val body = tip.body.lowercase()
            val matched = keywords.filter { it in title || it in body }
            val score = keywords.sumOf { kw ->
                (if (kw in title) 3 else 0) + (if (kw in body) 1 else 0)
            }
            GoalRankedTip(tip, score, matched)
        }.sortedWith(
            compareByDescending<GoalRankedTip> { it.score }
                .thenBy { it.tip.day }
                .thenBy { it.tip.title.lowercase() },
        )
    }

    fun tipsForGoal(goal: Goal, tips: List<TipItem>): List<TipItem> =
        rankedTips(goal, tips).map { it.tip }

    /**
     * The daily tip for [goal]: cycles through the goal-ranked list by
     * epoch day, so goal-relevant tips come first in the rotation and
     * every tip still appears. Null only when there are no tips.
     */
    fun tipForDay(goal: Goal, tips: List<TipItem>, epochDay: Long): TipItem? {
        if (tips.isEmpty()) return null
        val ordered = tipsForGoal(goal, tips)
        return ordered[Math.floorMod(epochDay, ordered.size.toLong()).toInt()]
    }

    fun listenPathForGoal(
        goal: Goal,
        podcasts: List<PodcastItem>,
        size: Int = 8,
    ): CurriculumPath {
        val priority = goalListenCategoryPriority[goal] ?: listenCategoryPriority
        val ordered = podcasts.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<PodcastItem>> {
                    categoryScore(priority, it.value.category) +
                        titleKeywordBonus(goal, it.value.title)
                }.thenBy { it.index },
            )
            .map { it.value.id }
        return CurriculumPath(
            "listen-${goal.name.lowercase()}",
            "${goal.label} listening path",
            ordered.take(size),
        )
    }

    fun readPathForGoal(
        goal: Goal,
        articles: List<ArticleItem>,
        size: Int = 12,
    ): CurriculumPath {
        val priority = goalReadCategoryPriority[goal] ?: readCategoryPriority
        val ordered = articles.sortedWith(
            compareByDescending<ArticleItem> {
                categoryScore(priority, it.category) + titleKeywordBonus(goal, it.title)
            }.thenBy { it.category }
                .thenBy { it.readMinutes }
                .thenBy { it.title.lowercase() },
        ).map { it.id }
        return CurriculumPath(
            "read-${goal.name.lowercase()}",
            "${goal.label} reading path",
            ordered.take(size),
        )
    }

    /**
     * Both curriculum paths in recommended order for [goal]:
     * performance goals listen first (temptation bundling on a walk),
     * urinary/general goals read the foundations first. Control listens
     * first — the pelvic-health episodes are the core skill.
     */
    fun recommendedPaths(
        goal: Goal,
        podcasts: List<PodcastItem>,
        articles: List<ArticleItem>,
    ): List<CurriculumPath> {
        val listen = listenPathForGoal(goal, podcasts)
        val read = readPathForGoal(goal, articles)
        return when (goal) {
            Goal.URINARY, Goal.GENERAL -> listOf(read, listen)
            Goal.CONTROL, Goal.FIRMNESS, Goal.STAMINA -> listOf(listen, read)
        }
    }

    /** Next unfinished item after [currentId] in the path, wrapping to the
     *  first unfinished item; null when the whole path is finished. */
    fun nextInPath(
        path: CurriculumPath,
        currentId: String?,
        state: Map<String, LibraryItemState>,
    ): String? {
        val ids = path.itemIds
        if (ids.isEmpty()) return null
        val start = if (currentId == null) 0 else (ids.indexOf(currentId) + 1).coerceAtLeast(0)
        for (offset in ids.indices) {
            val id = ids[(start + offset) % ids.size]
            if (id != currentId && !isComplete(state[id])) return id
        }
        return null
    }

    // ------------------------------------------------------------------
    // Progress
    // ------------------------------------------------------------------

    fun isComplete(state: LibraryItemState?): Boolean =
        state != null && (state.completed || state.progress >= COMPLETE_THRESHOLD)

    fun isInProgress(state: LibraryItemState?): Boolean =
        state != null && !isComplete(state) && state.progress > 0f

    fun pathProgress(
        path: CurriculumPath,
        state: Map<String, LibraryItemState>,
    ): PathProgress = PathProgress(
        done = path.itemIds.count { isComplete(state[it]) },
        total = path.itemIds.size,
    )

    fun progressFraction(
        itemIds: List<String>,
        state: Map<String, LibraryItemState>,
    ): Float = if (itemIds.isEmpty()) 0f
    else itemIds.count { isComplete(state[it]) }.toFloat() / itemIds.size.toFloat()

    /** Reading/listen progress only ever moves forward within an item,
     *  so a re-open at the top never erases a resume point. */
    fun mergedProgress(existing: Float, reported: Float): Float =
        maxOf(existing, reported).coerceIn(0f, 1f)

    /** True when a newly reported fraction is worth persisting. */
    fun shouldReportProgress(lastReported: Float, fraction: Float): Boolean =
        abs(fraction - lastReported) > 0.05f ||
            (fraction >= 0.99f && lastReported < 0.99f)

    // ------------------------------------------------------------------
    // Categories, search, filter
    // ------------------------------------------------------------------

    /** Distinct categories in first-appearance (seed) order. */
    fun categories(categories: Iterable<String>): List<String> =
        categories.filter { it.isNotBlank() }.distinct()

    fun matches(query: String, title: String, category: String): Boolean {
        val q = query.trim().lowercase()
        return q.isEmpty() ||
            title.lowercase().contains(q) ||
            category.lowercase().contains(q)
    }

    fun filterPodcasts(
        podcasts: List<PodcastItem>,
        query: String,
        category: String?,
    ): List<PodcastItem> = podcasts.filter {
        (category == null || it.category == category) && matches(query, it.title, it.category)
    }

    fun filterArticles(
        articles: List<ArticleItem>,
        query: String,
        category: String?,
    ): List<ArticleItem> = articles.filter {
        (category == null || it.category == category) && matches(query, it.title, it.category)
    }

    // ------------------------------------------------------------------
    // Saved + resume
    // ------------------------------------------------------------------

    fun savedIds(state: Map<String, LibraryItemState>): Set<String> =
        state.values.filter { it.saved }.map { it.itemId }.toSet()

    /** Saved items of one kind, most recently touched first. */
    fun <T> savedItems(
        items: List<T>,
        state: Map<String, LibraryItemState>,
        idOf: (T) -> String,
        titleOf: (T) -> String,
    ): List<T> = items
        .filter { state[idOf(it)]?.saved == true }
        .sortedWith(
            compareByDescending<T> { state[idOf(it)]?.updatedEpochDay ?: 0L }
                .thenBy { titleOf(it).lowercase() },
        )

    /** Most recently touched unfinished item (the resume candidate). */
    fun resumeId(
        itemIds: List<String>,
        state: Map<String, LibraryItemState>,
    ): String? = itemIds
        .filter { isInProgress(state[it]) }
        .maxWithOrNull(
            compareBy<String> { state[it]?.updatedEpochDay ?: 0L }
                .thenBy { state[it]?.progress ?: 0f },
        )

    fun resumePodcast(
        podcasts: List<PodcastItem>,
        state: Map<String, LibraryItemState>,
    ): PodcastItem? = resumeId(podcasts.map { it.id }, state)
        ?.let { id -> podcasts.firstOrNull { it.id == id } }

    fun resumeArticle(
        articles: List<ArticleItem>,
        state: Map<String, LibraryItemState>,
    ): ArticleItem? = resumeId(articles.map { it.id }, state)
        ?.let { id -> articles.firstOrNull { it.id == id } }

    /** The state to persist when the user taps save/unsave on an item,
     *  preserving any existing progress/completion. */
    fun toggledSaved(
        existing: LibraryItemState?,
        itemId: String,
        itemType: String,
        epochDay: Long,
    ): LibraryItemState = (existing ?: LibraryItemState(itemId, itemType)).copy(
        itemId = itemId,
        itemType = itemType,
        saved = !(existing?.saved ?: false),
        updatedEpochDay = epochDay,
    )
}
