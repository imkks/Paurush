package com.imkks.menshealth.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.imkks.menshealth.content.ArticleBody
import com.imkks.menshealth.content.ArticleItem
import com.imkks.menshealth.content.BundledMedia
import com.imkks.menshealth.content.ContentData
import com.imkks.menshealth.content.GuideBody
import com.imkks.menshealth.content.PodcastItem
import com.imkks.menshealth.domain.CurriculumPath
import com.imkks.menshealth.domain.DownloadRecord
import com.imkks.menshealth.domain.DownloadState
import com.imkks.menshealth.domain.LibraryItemState
import com.imkks.menshealth.domain.LibraryLogic
import com.imkks.menshealth.domain.PathProgress
import com.imkks.menshealth.ui.components.AuroraCanvas
import com.imkks.menshealth.ui.components.AuroraProgressBar
import com.imkks.menshealth.ui.components.GlassCard
import com.imkks.menshealth.ui.components.GlassChip
import com.imkks.menshealth.ui.components.GlassIconButton
import com.imkks.menshealth.ui.components.HeroCard
import com.imkks.menshealth.ui.components.TagPill
import com.imkks.menshealth.ui.components.PrimaryCta
import com.imkks.menshealth.ui.components.ScreenHeader
import com.imkks.menshealth.ui.components.rememberBundledCover
import com.imkks.menshealth.ui.theme.Aurora
import com.imkks.menshealth.ui.theme.AuroraMotion
import com.imkks.menshealth.ui.theme.AuroraRadius
import kotlin.math.roundToInt

/**
 * Library (Stitch Batch 3): Listen / Read / Guides / Saved over the real
 * catalogue, curriculum paths with real progress, honest download states.
 * Stateless — the coordinator wires navigation, persistence (via
 * [LibraryLogic.toggledSaved] states handed to onToggleSaved) and the
 * podcast player. Covers are the real bundled WebP art
 * (assets/media/covers/, resolved via BundledMedia) with the aurora
 * typography tile as fallback for guides/missing assets; no stock
 * imagery, no fake stats, no comments/likes.
 */

private enum class LibrarySegment(val label: String) {
    LISTEN("Listen"), READ("Read"), GUIDES("Guides"), SAVED("Saved")
}

/** One rendered library row, whatever the underlying item kind. */
private data class LibraryRowUi(
    val key: String,
    val title: String,
    val category: String,
    /** Seed coverPath for the bundled cover; blank for guides. */
    val coverPath: String,
    val meta: String,
    val saved: Boolean,
    val progress: Float,
    val progressLabel: String?,
    val download: DownloadRecord?,
    val sizeMb: Double?,
    val onClick: () -> Unit,
    val onToggleSaved: () -> Unit,
)

@Composable
fun LibraryHomeScreen(
    content: ContentData,
    goal: com.imkks.menshealth.domain.Goal = com.imkks.menshealth.domain.Goal.GENERAL,
    libraryState: Map<String, LibraryItemState>,
    downloads: Map<String, DownloadRecord>,
    onPodcast: (String) -> Unit,
    onArticle: (String) -> Unit,
    onGuide: (String) -> Unit,
    onOpenDownloads: () -> Unit,
    onAvatar: () -> Unit,
    onToggleSaved: (LibraryItemState) -> Unit,
    /**
     * Retained for call-site compatibility; calculators live on Progress
     * now, so Library no longer renders an entry card for them.
     */
    @Suppress("UNUSED_PARAMETER") onOpenCalculators: (() -> Unit)? = null,
) {
    var segment by remember { mutableStateOf(LibrarySegment.LISTEN) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    var category by remember { mutableStateOf<String?>(null) }

    // Stage filter: lists/search/counts show visible stages only;
    // Saved below keeps the full catalogue so saved items stay readable.
    val podcasts = content.visiblePodcasts
    val articles = content.visibleArticles
    val guides = content.visibleGuides
    val listenPath = remember(content, goal) { LibraryLogic.listenPathForGoal(goal, podcasts) }
    val readPath = remember(content, goal) { LibraryLogic.readPathForGoal(goal, articles) }
    val categories = when (segment) {
        LibrarySegment.LISTEN -> LibraryLogic.categories(podcasts.map { it.category })
        LibrarySegment.READ -> LibraryLogic.categories(articles.map { it.category })
        else -> emptyList()
    }

    fun toggle(id: String, type: String) = onToggleSaved(
        LibraryLogic.toggledSaved(libraryState[id], id, type, todayEpochDay()),
    )

    fun podcastRow(p: PodcastItem, typeLabel: String? = null): LibraryRowUi {
        val state = libraryState[p.id]
        val leftSec = when {
            state == null || !LibraryLogic.isInProgress(state) -> null
            state.positionSec > 0 -> (p.durationSec - state.positionSec).coerceAtLeast(0)
            else -> (p.durationSec * (1f - state.progress)).roundToInt()
        }
        return LibraryRowUi(
            key = "podcast-${p.id}",
            title = p.title,
            category = p.category,
            coverPath = p.coverPath,
            meta = listOfNotNull(
                typeLabel, p.category, formatClock(p.durationSec),
                if (LibraryLogic.isComplete(state)) "Listened" else null,
            ).joinToString(" · "),
            saved = state?.saved == true,
            progress = state?.progress ?: 0f,
            progressLabel = leftSec?.let { "${formatClock(it)} left" },
            download = downloads[p.id],
            sizeMb = p.sizeMb,
            onClick = { onPodcast(p.id) },
            onToggleSaved = { toggle(p.id, LibraryLogic.TYPE_PODCAST) },
        )
    }

    fun articleRow(a: ArticleItem, type: String, typeLabel: String? = null): LibraryRowUi {
        val state = libraryState[a.id]
        val isGuide = type == LibraryLogic.TYPE_GUIDE
        return LibraryRowUi(
            key = "$type-${a.id}",
            title = a.title,
            category = a.category,
            coverPath = a.coverPath,
            meta = listOfNotNull(
                typeLabel,
                if (isGuide) "Guide" else a.category,
                "${a.readMinutes} min",
                if (LibraryLogic.isComplete(state)) "Read" else null,
            ).joinToString(" · "),
            saved = state?.saved == true,
            progress = state?.progress ?: 0f,
            progressLabel = if (LibraryLogic.isInProgress(state)) {
                "${((state?.progress ?: 0f) * 100).roundToInt()}%"
            } else {
                null
            },
            download = null,
            sizeMb = null,
            onClick = { if (isGuide) onGuide(a.id) else onArticle(a.id) },
            onToggleSaved = { toggle(a.id, type) },
        )
    }

    val rows: List<LibraryRowUi> = when (segment) {
        LibrarySegment.LISTEN ->
            LibraryLogic.filterPodcasts(podcasts, query, category).map { podcastRow(it) }
        LibrarySegment.READ ->
            LibraryLogic.filterArticles(articles, query, category)
                .map { articleRow(it, LibraryLogic.TYPE_ARTICLE) }
        LibrarySegment.GUIDES ->
            LibraryLogic.filterArticles(guides, query, null)
                .map { articleRow(it, LibraryLogic.TYPE_GUIDE) }
        LibrarySegment.SAVED -> {
            val savedPodcasts = LibraryLogic.savedItems(
                content.podcasts, libraryState, { it.id }, { it.title },
            ).filter { LibraryLogic.matches(query, it.title, it.category) }
                .map { podcastRow(it, typeLabel = "Podcast") }
            val savedArticles = LibraryLogic.savedItems(
                content.articles, libraryState, { it.id }, { it.title },
            ).filter { LibraryLogic.matches(query, it.title, it.category) }
                .map { articleRow(it, LibraryLogic.TYPE_ARTICLE, typeLabel = "Article") }
            val savedGuides = LibraryLogic.savedItems(
                content.guides, libraryState, { it.id }, { it.title },
            ).filter { LibraryLogic.matches(query, it.title, it.category) }
                .map { articleRow(it, LibraryLogic.TYPE_GUIDE, typeLabel = "Guide") }
            savedPodcasts + savedArticles + savedGuides
        }
    }
    val savedCount = LibraryLogic.savedIds(libraryState).size
    val searching = query.isNotBlank() || category != null

    AuroraCanvas {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        ScreenHeader(title = "Library", onAvatar = onAvatar)
                    }
                    Spacer(Modifier.width(8.dp))
                    GlassIconButton(
                        icon = if (searchOpen) Icons.Filled.Close else Icons.Filled.Search,
                        contentDescription = if (searchOpen) "Close search" else "Search",
                        tint = if (searchOpen) Aurora.Signal else Aurora.TextMuted,
                        onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) query = ""
                        },
                    )
                }
            }
            item {
                SegmentedControl(
                    segment = segment,
                    counts = mapOf(
                        LibrarySegment.LISTEN to podcasts.size,
                        LibrarySegment.READ to articles.size,
                        LibrarySegment.GUIDES to guides.size,
                        LibrarySegment.SAVED to savedCount,
                    ),
                    onSelect = { segment = it; category = null },
                )
            }
            if (searchOpen) {
                item {
                    // Dark glass search (Batch 3 correction: never solid white).
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                when (segment) {
                                    LibrarySegment.LISTEN -> "Search episodes"
                                    LibrarySegment.READ -> "Search articles"
                                    LibrarySegment.GUIDES -> "Search guides"
                                    LibrarySegment.SAVED -> "Search saved"
                                },
                                color = Aurora.TextMuted,
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = null, tint = Aurora.TextMuted)
                        },
                        trailingIcon = if (query.isNotEmpty()) {
                            {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Clear search",
                                        tint = Aurora.TextMuted,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { focusManager.clearFocus() },
                        ),
                        shape = RoundedCornerShape(AuroraRadius.Md),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Aurora.TextPrimary,
                            unfocusedTextColor = Aurora.TextPrimary,
                            focusedBorderColor = Aurora.Signal,
                            unfocusedBorderColor = Aurora.GlassBorder,
                            focusedContainerColor = Aurora.GlassFill,
                            unfocusedContainerColor = Aurora.GlassFill,
                            cursorColor = Aurora.Signal,
                        ),
                    )
                }
            }
            if (categories.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            GlassChip("All", selected = category == null) { category = null }
                        }
                        items(categories, key = { it }) { name ->
                            GlassChip(name, selected = category == name) {
                                category = if (category == name) null else name
                            }
                        }
                    }
                }
            }
            if (!searching && segment == LibrarySegment.LISTEN) {
                item {
                    val template by rememberBundledCover(BundledMedia.PODCAST_TEMPLATE)
                    template?.let { bitmap ->
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Paurush podcast",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(132.dp)
                                .clip(RoundedCornerShape(AuroraRadius.Md)),
                        )
                    }
                }
            }
            if (!searching) {
                // Curriculum hero; resume folds into it as the Continue
                // state instead of a second card saying the same thing.
                item {
                    when (segment) {
                        LibrarySegment.LISTEN -> {
                            val resume = LibraryLogic.resumePodcast(
                                podcasts, libraryState,
                            )
                            val next = LibraryLogic.nextInPath(
                                listenPath, null, libraryState,
                            )?.let { id -> podcasts.firstOrNull { it.id == id } }
                            val focus = resume ?: next
                            CurriculumCard(
                                path = listenPath,
                                progress = LibraryLogic.pathProgress(
                                    listenPath, libraryState,
                                ),
                                verb = "listened",
                                coverTitle = focus?.title,
                                coverCategory = focus?.category ?: "Podcast",
                                coverPath = focus?.coverPath,
                                continueTitle = resume?.title,
                                continueProgress = resume?.let {
                                    libraryState[it.id]?.progress ?: 0f
                                },
                                nextTitle = next?.title,
                                onClick = focus?.let { item -> { onPodcast(item.id) } },
                            )
                        }
                        LibrarySegment.READ -> {
                            val resume = LibraryLogic.resumeArticle(
                                articles, libraryState,
                            )
                            val next = LibraryLogic.nextInPath(
                                readPath, null, libraryState,
                            )?.let { id -> articles.firstOrNull { it.id == id } }
                            val focus = resume ?: next
                            CurriculumCard(
                                path = readPath,
                                progress = LibraryLogic.pathProgress(
                                    readPath, libraryState,
                                ),
                                verb = "read",
                                coverTitle = focus?.title,
                                coverCategory = focus?.category ?: "Article",
                                coverPath = focus?.coverPath,
                                continueTitle = resume?.title,
                                continueProgress = resume?.let {
                                    libraryState[it.id]?.progress ?: 0f
                                },
                                nextTitle = next?.title,
                                onClick = focus?.let { item -> { onArticle(item.id) } },
                            )
                        }
                        // Guides/Saved need no intro card: the segment
                        // count and the rows say it. Downloads keeps one
                        // quiet chip here (and its Settings row).
                        LibrarySegment.GUIDES -> Unit
                        LibrarySegment.SAVED -> Row {
                            GlassChip("Downloads & storage") { onOpenDownloads() }
                        }
                    }
                }
            }
            val downloadedCount = downloads.values.count {
                it.state == DownloadState.DONE
            }
            if (downloadedCount > 0) {
                item {
                    Row {
                        TagPill(
                            text = "$downloadedCount downloaded · works offline",
                            icon = Icons.Filled.Check,
                        )
                    }
                }
            }
            if (rows.isEmpty()) {
                item {
                    EmptyState(
                        icon = when {
                            searching -> Icons.Filled.Search
                            segment == LibrarySegment.SAVED -> Icons.Filled.Bookmark
                            else -> Icons.Filled.Info
                        },
                        title = when {
                            segment == LibrarySegment.SAVED && savedCount == 0 -> "Nothing saved yet"
                            searching -> "No matches"
                            else -> "Nothing here yet"
                        },
                        body = when {
                            segment == LibrarySegment.SAVED && savedCount == 0 ->
                                "Bookmark anything. It lands here."
                            searching -> "No match for “${query.trim()}”" +
                                (category?.let { " in $it" } ?: "") + "."
                            else -> "Not loaded yet."
                        },
                        actionLabel = if (searching) "Clear search" else null,
                        onAction = if (searching) {
                            { query = ""; category = null }
                        } else {
                            null
                        },
                    )
                }
            } else {
                items(rows, key = { it.key }) { row -> LibraryRow(row) }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun PodcastDetailScreen(
    podcast: PodcastItem,
    state: LibraryItemState?,
    download: DownloadRecord?,
    manifestPlaceholder: Boolean,
    nextPodcast: PodcastItem?,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onToggleSaved: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val downloaded = download?.state == DownloadState.DONE
    val inProgress = LibraryLogic.isInProgress(state)
    val resumeSec = when {
        state == null -> 0
        state.positionSec > 0 -> state.positionSec
        else -> (podcast.durationSec * state.progress).roundToInt()
    }
    AuroraCanvas {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                DetailTopBar(
                    saved = state?.saved == true,
                    saveTitle = podcast.title,
                    onBack = onBack,
                    onToggleSaved = onToggleSaved,
                )
            }
            item {
                CoverTile(
                    podcast.title, podcast.category,
                    large = true, coverPath = podcast.coverPath,
                )
            }
            item {
                Column {
                    RitualEyebrow(podcast.category)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        podcast.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Aurora.TextPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        listOfNotNull(
                            formatClock(podcast.durationSec),
                            if (podcast.sizeMb > 0) formatMb(podcast.sizeMb) else null,
                            when {
                                downloaded -> "Downloaded"
                                LibraryLogic.isComplete(state) -> "Listened"
                                inProgress -> "${formatClock((podcast.durationSec - resumeSec).coerceAtLeast(0))} left"
                                else -> null
                            },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextMuted,
                    )
                    if (inProgress) {
                        Spacer(Modifier.height(12.dp))
                        ProgressBar(
                            fraction = state?.progress ?: 0f,
                            contentDescription = "${(((state?.progress ?: 0f)) * 100).roundToInt()} percent listened",
                        )
                    }
                }
            }
            item {
                PrimaryCta(
                    text = when {
                        LibraryLogic.isComplete(state) -> "Play again"
                        inProgress -> "Resume at ${formatClock(resumeSec)}"
                        else -> "Play episode"
                    },
                    icon = Icons.Filled.PlayArrow,
                    onClick = onPlay,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Downloaded = quiet meta pill, not a dead button.
                    GlassChip(
                        text = downloadLabel(download, podcast.sizeMb),
                        icon = if (downloaded) Icons.Filled.Check else null,
                        selected = false,
                        onClick = if (downloaded) null else onDownload,
                    )
                }
            }
            if (manifestPlaceholder && !downloaded) {
                item {
                    Text(
                        "Not downloaded. No connection.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextMuted,
                    )
                }
            } else if (downloaded) {
                item {
                    Text(
                        "Downloaded · offline",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextMuted,
                    )
                }
            }
            if (nextPodcast != null) {
                item {
                    GlassCard(Modifier.fillMaxWidth(), onClick = onNext) {
                        RitualEyebrow("Up next")
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    nextPodcast.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Aurora.TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${nextPodcast.category} · ${formatClock(nextPodcast.durationSec)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Aurora.TextMuted,
                                )
                            }
                            Icon(
                                Icons.Filled.KeyboardArrowRight,
                                contentDescription = "Open next episode: ${nextPodcast.title}",
                                tint = Aurora.TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun ArticleReaderScreen(
    article: ArticleItem,
    body: ArticleBody?,
    state: LibraryItemState?,
    nextArticle: ArticleItem?,
    onProgress: (Float) -> Unit,
    onToggleSaved: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val listState = rememberLazyListState()
    val fraction by rememberReadingFraction(listState)
    ReportReadingProgress(article.id, fraction, state?.progress ?: 0f, onProgress)
    var expandedFaq by remember(article.id) { mutableIntStateOf(-1) }

    AuroraCanvas {
        Column(Modifier.fillMaxSize()) {
            ReadingProgressBar(fraction)
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    DetailTopBar(
                        saved = state?.saved == true,
                        saveTitle = article.title,
                        onBack = onBack,
                        onToggleSaved = onToggleSaved,
                    )
                }
                item {
                    CoverTile(
                        article.title, article.category,
                        large = true, coverPath = article.coverPath,
                    )
                }
                item {
                    Column {
                        RitualEyebrow(article.category)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            article.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            listOfNotNull(
                                "${article.readMinutes} min",
                                if (state?.saved == true) "Saved" else null,
                                if (LibraryLogic.isComplete(state)) "Read" else null,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                        )
                    }
                }
                if (body == null) {
                    item {
                        EmptyState(
                            title = "Not in this build",
                            body = "Try another article.",
                        )
                    }
                } else {
                    if (body.summary.isNotBlank()) {
                        item {
                            GlassCard(Modifier.fillMaxWidth(), strong = true) {
                                RitualEyebrow("Key takeaway")
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    body.summary,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Aurora.TextPrimary,
                                )
                            }
                        }
                    }
                    for ((sectionIndex, section) in body.sections.withIndex()) {
                        if (section.heading.isNotBlank()) {
                            item(key = "h-$sectionIndex") {
                                Text(
                                    section.heading,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Aurora.TextPrimary,
                                )
                            }
                        }
                        items(
                            section.paragraphs.indices.toList(),
                            key = { "p-$sectionIndex-$it" },
                        ) { paragraphIndex ->
                            Text(
                                section.paragraphs[paragraphIndex],
                                style = MaterialTheme.typography.bodyLarge,
                                color = Aurora.TextPrimary,
                            )
                        }
                    }
                    if (body.faqs.isNotEmpty()) {
                        item {
                            Text(
                                "Common questions",
                                style = MaterialTheme.typography.titleLarge,
                                color = Aurora.TextPrimary,
                            )
                        }
                        items(body.faqs.indices.toList(), key = { "faq-$it" }) { index ->
                            val faq = body.faqs[index]
                            val expanded = expandedFaq == index
                            GlassCard(
                                Modifier.fillMaxWidth(),
                                onClick = { expandedFaq = if (expanded) -1 else index },
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        faq.question,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Aurora.TextPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        if (expanded) Icons.Filled.KeyboardArrowDown
                                        else Icons.Filled.KeyboardArrowRight,
                                        contentDescription = if (expanded) {
                                            "Collapse answer"
                                        } else {
                                            "Expand answer"
                                        },
                                        tint = Aurora.TextMuted,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                val faqReduced = rememberReducedMotion()
                                AnimatedVisibility(
                                    visible = expanded,
                                    enter = expandVertically(
                                        tween(
                                            durationMillis = if (faqReduced) {
                                                0
                                            } else {
                                                AuroraMotion.StandardMs
                                            },
                                            easing = AuroraMotion.Easing,
                                        ),
                                    ) + fadeIn(
                                        tween(
                                            durationMillis = if (faqReduced) {
                                                0
                                            } else {
                                                AuroraMotion.StandardMs
                                            },
                                        ),
                                    ),
                                    exit = shrinkVertically(
                                        tween(
                                            durationMillis = if (faqReduced) {
                                                0
                                            } else {
                                                AuroraMotion.StandardMs
                                            },
                                            easing = AuroraMotion.Easing,
                                        ),
                                    ) + fadeOut(
                                        tween(
                                            durationMillis = if (faqReduced) {
                                                0
                                            } else {
                                                AuroraMotion.StandardMs
                                            },
                                        ),
                                    ),
                                ) {
                                    Column {
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            faq.answer,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Aurora.TextMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (nextArticle != null) {
                    item {
                        GlassCard(Modifier.fillMaxWidth(), onClick = onNext) {
                            RitualEyebrow("Next in your path")
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        nextArticle.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Aurora.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${nextArticle.readMinutes} min · ${nextArticle.category}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Aurora.TextMuted,
                                    )
                                }
                                Icon(
                                    Icons.Filled.KeyboardArrowRight,
                                    contentDescription = "Open next article: ${nextArticle.title}",
                                    tint = Aurora.Signal,
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
fun GuideReaderScreen(
    guide: ArticleItem,
    body: GuideBody?,
    state: LibraryItemState?,
    onProgress: (Float) -> Unit,
    onToggleSaved: () -> Unit,
    onBack: () -> Unit,
) {
    val listState = rememberLazyListState()
    val fraction by rememberReadingFraction(listState)
    ReportReadingProgress(guide.id, fraction, state?.progress ?: 0f, onProgress)
    // Guide bodies open with their own title as a heading paragraph.
    val paragraphs = remember(guide.id, body) {
        body?.paragraphs?.dropWhile { it.equals(guide.title, ignoreCase = true) }
            ?: emptyList()
    }

    AuroraCanvas {
        Column(Modifier.fillMaxSize()) {
            ReadingProgressBar(fraction)
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    DetailTopBar(
                        saved = state?.saved == true,
                        saveTitle = guide.title,
                        onBack = onBack,
                        onToggleSaved = onToggleSaved,
                    )
                }
                if (guide.coverPath.isNotBlank()) {
                    item {
                        CoverTile(
                            title = guide.title,
                            category = "Guide",
                            large = true,
                            coverPath = guide.coverPath,
                        )
                    }
                }
                item {
                    Column {
                        RitualEyebrow("Guide")
                        Spacer(Modifier.height(8.dp))
                        Text(
                            guide.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            listOfNotNull(
                                "${guide.readMinutes} min",
                                if (state?.saved == true) "Saved" else null,
                                if (LibraryLogic.isComplete(state)) "Read" else null,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Aurora.TextMuted,
                        )
                    }
                }
                if (body == null || paragraphs.isEmpty()) {
                    item {
                        EmptyState(
                            title = "Not in this build",
                            body = "Try another guide.",
                        )
                    }
                } else {
                    items(paragraphs.indices.toList(), key = { "g-$it" }) { index ->
                        val paragraph = paragraphs[index]
                        if (isGuideHeading(paragraph)) {
                            Text(
                                paragraph,
                                style = MaterialTheme.typography.titleLarge,
                                color = Aurora.TextPrimary,
                            )
                        } else {
                            Text(
                                paragraph,
                                style = MaterialTheme.typography.bodyLarge,
                                color = Aurora.TextPrimary,
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Reading progress
// ---------------------------------------------------------------------------

/** Approximate scroll fraction: first visible item (+ its offset) over the
 *  item count, pinned to 1 when the end is reached. */
@Composable
private fun rememberReadingFraction(listState: LazyListState): State<Float> =
    remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val first = info.visibleItemsInfo.firstOrNull()
            when {
                total <= 1 || first == null -> 0f
                !listState.canScrollForward && first.index > 0 -> 1f
                else -> {
                    val offsetFraction = if (first.size > 0) {
                        (-first.offset).toFloat() / first.size.toFloat()
                    } else {
                        0f
                    }
                    ((first.index + offsetFraction) / (total - 1).toFloat())
                        .coerceIn(0f, 1f)
                }
            }
        }
    }

/** Reports progress throttled (>0.05 steps, plus the finish line) and
 *  never below the already-saved progress, so re-opening at the top
 *  cannot erase a resume point. */
@Composable
private fun ReportReadingProgress(
    itemId: String,
    fraction: Float,
    savedProgress: Float,
    onProgress: (Float) -> Unit,
) {
    var lastReported by remember(itemId) { mutableFloatStateOf(savedProgress) }
    LaunchedEffect(fraction) {
        if (LibraryLogic.shouldReportProgress(lastReported, fraction)) {
            lastReported = fraction
            onProgress(fraction)
        }
    }
}

@Composable
private fun ReadingProgressBar(fraction: Float) {
    val reduced = rememberReducedMotion()
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(
            durationMillis = if (reduced) 0 else AuroraMotion.StandardMs,
            easing = AuroraMotion.Easing,
        ),
        label = "readingProgress",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .background(Aurora.GlassFill)
            .semantics {
                contentDescription = "${(fraction * 100).roundToInt()} percent read"
            },
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .height(4.dp)
                .background(Brush.horizontalGradient(listOf(Aurora.Crimson, Aurora.Signal))),
        )
    }
}

// ---------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------

@Composable
private fun SegmentedControl(
    segment: LibrarySegment,
    counts: Map<LibrarySegment, Int>,
    onSelect: (LibrarySegment) -> Unit,
) {
    // Separate filter chips (Stitch), not a trough.
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(LibrarySegment.entries.filter { (counts[it] ?: 0) > 0 || it == LibrarySegment.SAVED }, key = { it.name }) { entry ->
            GlassChip(
                text = entry.label,
                selected = entry == segment,
                modifier = Modifier.semantics {
                    contentDescription =
                        "${entry.label} tab, ${counts[entry] ?: 0} items"
                },
            ) { onSelect(entry) }
        }
    }
}

/**
 * Library hero: big cover of the item you continue/next, path dots,
 * one line. Resume is a state of this card, not a separate card.
 */
@Composable
private fun CurriculumCard(
    path: CurriculumPath,
    progress: PathProgress,
    verb: String,
    coverTitle: String?,
    coverCategory: String,
    coverPath: String?,
    continueTitle: String?,
    continueProgress: Float?,
    nextTitle: String?,
    onClick: (() -> Unit)?,
) {
    val featuredTitle = continueTitle ?: nextTitle ?: coverTitle ?: path.title
    HeroCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        if (verb == "listened") {
            // Waveform panel bound to the real featured episode (bar
            // heights derive from its title — decoration, not audio data).
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(AuroraRadius.Md))
                    .background(Aurora.Obsidian.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                    val bars = 28
                    val slot = size.width / bars
                    val seed = featuredTitle.hashCode()
                    repeat(bars) { i ->
                        val wave = kotlin.math.abs(
                            kotlin.math.sin((i + (seed % 7)) * 0.55f),
                        )
                        val h = size.height * (0.22f + 0.62f * wave)
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(Aurora.Ember, Aurora.Crimson),
                            ),
                            topLeft = Offset(
                                slot * i + slot * 0.28f,
                                (size.height - h) / 2f,
                            ),
                            size = Size(slot * 0.44f, h),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        } else {
            CoverTile(
                title = coverTitle ?: path.title,
                category = coverCategory,
                large = true,
                coverPath = coverPath,
            )
            Spacer(Modifier.height(20.dp))
        }
        Text(
            text = "FEATURED",
            style = MaterialTheme.typography.labelMedium,
            color = Aurora.TextMuted,
            letterSpacing = 1.6.sp,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    featuredTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Aurora.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    when {
                        progress.isComplete -> "Path complete"
                        continueTitle != null -> "Continue · " +
                            "${progress.done}/${progress.total} $verb"
                        else -> "${path.title} · ${progress.done}/${progress.total} $verb"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Aurora.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(16.dp))
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Aurora.Crimson),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Aurora.OnAccent,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        if (continueProgress != null && !progress.isComplete) {
            Spacer(Modifier.height(16.dp))
            ProgressBar(
                fraction = continueProgress,
                contentDescription =
                    "${(continueProgress * 100).roundToInt()} percent done, " +
                        "continue ${continueTitle.orEmpty()}",
            )
        }
    }
}

@Composable
private fun LibraryRow(row: LibraryRowUi) {
    GlassCard(
        Modifier.fillMaxWidth(),
        onClick = row.onClick,
        contentPadding = 12.dp,
        cornerRadius = AuroraRadius.Md,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverTile(row.title, row.category, large = false, coverPath = row.coverPath)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    row.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Aurora.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    row.meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = Aurora.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.progressLabel != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            ProgressBar(
                                fraction = row.progress,
                                contentDescription = row.progressLabel,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            row.progressLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = Aurora.Signal,
                        )
                    }
                }
            }
            if (row.sizeMb != null || row.download != null) {
                Spacer(Modifier.width(4.dp))
                DownloadBadge(row.download, row.sizeMb)
            }
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Aurora.TextMuted,
                modifier = Modifier.size(20.dp),
            )
            IconButton(onClick = row.onToggleSaved) {
                Icon(
                    if (row.saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (row.saved) {
                        "Remove ${row.title} from saved"
                    } else {
                        "Save ${row.title}"
                    },
                    tint = if (row.saved) Aurora.Signal else Aurora.TextMuted,
                )
            }
        }
    }
}

/** Honest per-episode download state: check when on device, live percent
 *  while downloading, otherwise the real size it would cost. */
@Composable
private fun DownloadBadge(download: DownloadRecord?, sizeMb: Double?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        when (download?.state) {
            DownloadState.DONE -> {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = "Downloaded",
                    tint = Aurora.Signal,
                    modifier = Modifier.size(20.dp),
                )
                Text("Saved", style = MaterialTheme.typography.labelMedium, color = Aurora.Signal)
            }
            DownloadState.DOWNLOADING, DownloadState.PAUSED -> {
                val percent = if (download.totalBytes > 0) {
                    (download.bytesDownloaded * 100 / download.totalBytes).toInt()
                } else {
                    0
                }
                Text(
                    "$percent%",
                    style = MaterialTheme.typography.labelLarge,
                    color = Aurora.Signal,
                    modifier = Modifier.semantics {
                        contentDescription =
                            if (download.state == DownloadState.PAUSED) {
                                "Download paused at $percent percent"
                            } else {
                                "Downloading, $percent percent"
                            }
                    },
                )
                Text(
                    if (download.state == DownloadState.PAUSED) "Paused" else "Downloading",
                    style = MaterialTheme.typography.labelMedium,
                    color = Aurora.TextMuted,
                )
            }
            DownloadState.QUEUED -> Text(
                "Queued",
                style = MaterialTheme.typography.labelMedium,
                color = Aurora.TextMuted,
            )
            DownloadState.FAILED -> Text(
                "Retry",
                style = MaterialTheme.typography.labelMedium,
                color = Aurora.TextMuted,
                modifier = Modifier.semantics {
                    contentDescription = "Download failed, tap episode to retry"
                },
            )
            else -> {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Not downloaded",
                    tint = Aurora.TextMuted,
                    modifier = Modifier.size(20.dp),
                )
                if (sizeMb != null && sizeMb > 0) {
                    Text(
                        formatMb(sizeMb),
                        style = MaterialTheme.typography.labelMedium,
                        color = Aurora.TextMuted,
                        modifier = Modifier.semantics {
                            contentDescription = "Not downloaded, ${formatMb(sizeMb)}"
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailTopBar(
    saved: Boolean,
    saveTitle: String,
    onBack: () -> Unit,
    onToggleSaved: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        GlassIconButton(
            icon = Icons.Filled.ArrowBack,
            contentDescription = "Back",
            onClick = onBack,
            tint = Aurora.TextPrimary,
        )
        Spacer(Modifier.weight(1f))
        GlassIconButton(
            icon = Icons.Filled.Bookmark,
            contentDescription = if (saved) {
                "Remove $saveTitle from saved"
            } else {
                "Save $saveTitle"
            },
            onClick = onToggleSaved,
            tint = if (saved) Aurora.Signal else Aurora.TextMuted,
        )
    }
}

@Composable
private fun EmptyState(
    title: String,
    body: String,
    icon: ImageVector = Icons.Filled.Bookmark,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    EmptyMoment(
        icon = icon,
        title = title,
        body = body,
        modifier = Modifier.fillMaxWidth(),
        action = if (actionLabel != null && onAction != null) {
            { GlassChip(actionLabel) { onAction() } }
        } else {
            null
        },
    )
}

/** Category iconography for cover tiles (core icons only). */
private fun categoryIcon(category: String): ImageVector = when {
    category.contains("Pelvic", ignoreCase = true) -> Icons.Filled.MonitorHeart
    category.contains("Sexual", ignoreCase = true) ||
        category.contains("Performance", ignoreCase = true) -> Icons.Filled.Favorite
    category.contains("Fitness", ignoreCase = true) -> Icons.Filled.Person
    category.contains("Science", ignoreCase = true) ||
        category.contains("Research", ignoreCase = true) -> Icons.Filled.Science
    category.contains("Relationship", ignoreCase = true) ||
        category.contains("Intimacy", ignoreCase = true) -> Icons.Filled.Favorite
    category.contains("Prostate", ignoreCase = true) ||
        category.contains("Recovery", ignoreCase = true) -> Icons.Filled.Refresh
    category.contains("Guide", ignoreCase = true) -> Icons.Filled.List
    else -> Icons.Filled.PlayArrow
}

/**
 * Cover tile: the real bundled cover (WebP in assets/media/covers/,
 * decoded off-thread and LRU-cached by [rememberBundledCover]) over the
 * deterministic aurora gradient. While it loads, and for guides or any
 * missing asset, the gradient + monogram typography tile shows instead —
 * the row is never blank.
 */
@Composable
private fun CoverTile(
    title: String,
    category: String,
    large: Boolean,
    coverPath: String? = null,
) {
    val cover by rememberBundledCover(coverPath)
    // Deep palettes only — rows stay quiet, the hero carries the colour.
    val palettes = listOf(
        Aurora.Ruby to Aurora.EmberDeep,
        Aurora.EmberDeep to Aurora.Ruby,
        Aurora.EmberSoft to Aurora.Obsidian,
        Aurora.EmberDeep to Aurora.EmberSoft,
    )
    val (start, end) = palettes[(title.hashCode() and Int.MAX_VALUE) % palettes.size]
    val shape = RoundedCornerShape(if (large) AuroraRadius.Hero else AuroraRadius.Sm)
    Box(
        modifier = Modifier
            .then(if (large) Modifier.fillMaxWidth().height(216.dp) else Modifier.size(56.dp))
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(start.copy(alpha = 0.85f), end.copy(alpha = 0.95f)),
                ),
            )
            .border(1.dp, Aurora.GlassBorder, shape),
    ) {
        val bitmap = cover
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "$title cover",
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
            if (large) {
                // Bottom scrim + category so the art sits in the Aurora
                // system instead of reading as a pasted rectangle.
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Aurora.Obsidian.copy(alpha = 0.72f),
                                ),
                                startY = 90f,
                            ),
                        ),
                )
                Text(
                    category,
                    style = MaterialTheme.typography.labelMedium,
                    color = Aurora.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
            return@Box
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(if (large) 20.dp else 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(if (large) 52.dp else 36.dp)
                        .clip(CircleShape)
                        .background(Aurora.Obsidian.copy(alpha = 0.35f))
                        .border(1.dp, Aurora.TextPrimary.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = null,
                        tint = Aurora.TextPrimary,
                        modifier = Modifier.size(if (large) 28.dp else 20.dp),
                    )
                }
                if (large) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        category,
                        style = MaterialTheme.typography.labelMedium,
                        color = Aurora.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (large) {
                Spacer(Modifier.height(12.dp))
                Text(
                    monogram(title),
                    style = MaterialTheme.typography.displaySmall,
                    color = Aurora.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
            } else {
                // Small tile: icon medallion + monogram only — the row
                // beside it already names the category.
                Spacer(Modifier.weight(1f))
                Text(
                    monogram(title),
                    style = MaterialTheme.typography.labelLarge,
                    color = Aurora.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float, contentDescription: String) {
    AuroraProgressBar(progress = fraction, contentDescription = contentDescription)
}

// ---------------------------------------------------------------------------
// Formatting helpers
// ---------------------------------------------------------------------------

private fun downloadLabel(download: DownloadRecord?, sizeMb: Double): String =
    when (download?.state) {
        DownloadState.DONE -> "Downloaded"
        DownloadState.DOWNLOADING -> {
            val percent = if (download.totalBytes > 0) {
                (download.bytesDownloaded * 100 / download.totalBytes).toInt()
            } else {
                0
            }
            "Downloading $percent%"
        }
        DownloadState.QUEUED -> "Queued"
        DownloadState.PAUSED -> "Resume download"
        DownloadState.FAILED -> "Retry download"
        else -> if (sizeMb > 0) "Download · ${formatMb(sizeMb)}" else "Download"
    }

private fun monogram(title: String): String =
    title.split(Regex("[^A-Za-z0-9]+"))
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifEmpty { "MH" }

private fun isGuideHeading(paragraph: String): Boolean =
    paragraph.length <= 64 &&
        paragraph.split(' ').size <= 9 &&
        paragraph.lastOrNull() !in listOf('.', '!', '?', ':', ';', ',')

private fun formatClock(totalSec: Int): String {
    val sec = totalSec.coerceAtLeast(0)
    val hours = sec / 3600
    val minutes = (sec % 3600) / 60
    val seconds = sec % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private fun formatMb(sizeMb: Double): String =
    if (sizeMb >= 100) "%.0f MB".format(sizeMb) else "%.1f MB".format(sizeMb)

private fun todayEpochDay(): Long = System.currentTimeMillis() / 86_400_000L
