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
    /** Self-assessment calculators entry; hidden when null. */
    onOpenCalculators: (() -> Unit)? = null,
) {
    var segment by remember { mutableStateOf(LibrarySegment.LISTEN) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }

    val listenPath = remember(content, goal) { LibraryLogic.listenPathForGoal(goal, content.podcasts) }
    val readPath = remember(content, goal) { LibraryLogic.readPathForGoal(goal, content.articles) }
    val categories = when (segment) {
        LibrarySegment.LISTEN -> LibraryLogic.categories(content.podcasts.map { it.category })
        LibrarySegment.READ -> LibraryLogic.categories(content.articles.map { it.category })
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
                if (isGuide) "Short guide" else a.category,
                "${a.readMinutes} min read",
                if (LibraryLogic.isComplete(state)) "Read" else null,
            ).joinToString(" · "),
            saved = state?.saved == true,
            progress = state?.progress ?: 0f,
            progressLabel = if (LibraryLogic.isInProgress(state)) {
                "${((state?.progress ?: 0f) * 100).roundToInt()}% read"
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
            LibraryLogic.filterPodcasts(content.podcasts, query, category).map { podcastRow(it) }
        LibrarySegment.READ ->
            LibraryLogic.filterArticles(content.articles, query, category)
                .map { articleRow(it, LibraryLogic.TYPE_ARTICLE) }
        LibrarySegment.GUIDES ->
            LibraryLogic.filterArticles(content.guides, query, null)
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
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ScreenHeader(
                    title = "Library",
                    subtitle = "Learn on your walk, read after training",
                    onAvatar = onAvatar,
                )
            }
            item {
                SegmentedControl(
                    segment = segment,
                    counts = mapOf(
                        LibrarySegment.LISTEN to content.podcasts.size,
                        LibrarySegment.READ to content.articles.size,
                        LibrarySegment.GUIDES to content.guides.size,
                        LibrarySegment.SAVED to savedCount,
                    ),
                    onSelect = { segment = it; category = null },
                )
            }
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
                    shape = RoundedCornerShape(AuroraRadius.Md),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Aurora.TextPrimary,
                        unfocusedTextColor = Aurora.TextPrimary,
                        focusedBorderColor = Aurora.Teal,
                        unfocusedBorderColor = Aurora.GlassBorder,
                        focusedContainerColor = Aurora.GlassFill,
                        unfocusedContainerColor = Aurora.GlassFill,
                        cursorColor = Aurora.Mint,
                    ),
                )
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
            if (!searching) {
                item {
                    when (segment) {
                        LibrarySegment.LISTEN -> CurriculumCard(
                            path = listenPath,
                            progress = LibraryLogic.pathProgress(listenPath, libraryState),
                            verb = "listened",
                            footer = "Listen on your walk",
                            nextTitle = LibraryLogic.nextInPath(listenPath, null, libraryState)
                                ?.let { id -> content.podcasts.firstOrNull { it.id == id }?.title },
                            onClick = LibraryLogic.nextInPath(listenPath, null, libraryState)
                                ?.let { id -> { onPodcast(id) } },
                        )
                        LibrarySegment.READ -> CurriculumCard(
                            path = readPath,
                            progress = LibraryLogic.pathProgress(readPath, libraryState),
                            verb = "read",
                            footer = "One article after training",
                            nextTitle = LibraryLogic.nextInPath(readPath, null, libraryState)
                                ?.let { id -> content.articles.firstOrNull { it.id == id }?.title },
                            onClick = LibraryLogic.nextInPath(readPath, null, libraryState)
                                ?.let { id -> { onArticle(id) } },
                        )
                        LibrarySegment.GUIDES -> GlassCard(Modifier.fillMaxWidth()) {
                            Eyebrow("Short guides")
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "${content.guides.size} quick reads",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Aurora.TextPrimary,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Partner, intimacy and performance-anxiety basics — " +
                                    "each one a couple of minutes, bundled for offline reading.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Aurora.TextMuted,
                            )
                        }
                        LibrarySegment.SAVED -> if (savedCount > 0) {
                            GlassCard(Modifier.fillMaxWidth()) {
                                Eyebrow("Saved")
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "$savedCount saved ${if (savedCount == 1) "item" else "items"}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Aurora.TextPrimary,
                                )
                                Spacer(Modifier.height(12.dp))
                                GlassChip("Downloads & storage") { onOpenDownloads() }
                            }
                        } else {
                            // Empty state below carries the message; just
                            // keep the downloads entry reachable.
                            Row {
                                GlassChip("Downloads & storage") { onOpenDownloads() }
                            }
                        }
                    }
                }
                if (segment == LibrarySegment.LISTEN) {
                    item {
                        Row {
                            GlassChip("Downloads & storage") { onOpenDownloads() }
                        }
                    }
                }
                // Resume card: the open loop, exactly where they left off.
                val resumePodcast = if (segment == LibrarySegment.LISTEN) {
                    LibraryLogic.resumePodcast(content.podcasts, libraryState)
                } else {
                    null
                }
                val resumeArticle = if (segment == LibrarySegment.READ) {
                    LibraryLogic.resumeArticle(content.articles, libraryState)
                } else {
                    null
                }
                if (resumePodcast != null) {
                    item {
                        ResumeCard(
                            title = resumePodcast.title,
                            meta = "Episode · ${formatClock(resumePodcast.durationSec)}",
                            progress = libraryState[resumePodcast.id]?.progress ?: 0f,
                        ) { onPodcast(resumePodcast.id) }
                    }
                }
                if (resumeArticle != null) {
                    item {
                        ResumeCard(
                            title = resumeArticle.title,
                            meta = "Article · ${resumeArticle.readMinutes} min read",
                            progress = libraryState[resumeArticle.id]?.progress ?: 0f,
                        ) { onArticle(resumeArticle.id) }
                    }
                }
            }
            if (onOpenCalculators != null) {
                item {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onOpenCalculators,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.MonitorHeart,
                                contentDescription = null,
                                tint = Aurora.TextMuted,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Monthly check-in",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Aurora.TextPrimary,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Nine on-device checks — erectile function, " +
                                        "symptoms, hold time and more. Results " +
                                        "stay on this phone.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Aurora.TextMuted,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Aurora.TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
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
                                "Tap the bookmark on any episode, article or guide and it " +
                                    "will wait for you here."
                            searching -> "Nothing matches “${query.trim()}”" +
                                (category?.let { " in $it" } ?: "") + ". Try a shorter search."
                            else -> "Content will appear here once the library is loaded."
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
                    Eyebrow(podcast.category)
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
                    onClick = onPlay,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionChip(
                        text = downloadLabel(download, podcast.sizeMb),
                        icon = if (downloaded) Icons.Filled.Check else null,
                        selected = downloaded,
                        onClick = if (downloaded) ({}) else onDownload,
                    )
                }
            }
            if (manifestPlaceholder && !downloaded) {
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Filled.Info,
                                contentDescription = null,
                                tint = Aurora.TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "Streaming and downloads aren't available yet — the " +
                                    "library server isn't configured. This episode will " +
                                    "play and download here once it is. Nothing is locked " +
                                    "or paywalled; the catalogue and your place in it are " +
                                    "already saved on this device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Aurora.TextMuted,
                            )
                        }
                    }
                }
            } else if (downloaded) {
                item {
                    Text(
                        "Downloaded — plays offline, no connection needed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Aurora.TextMuted,
                    )
                }
            }
            if (nextPodcast != null) {
                item {
                    GlassCard(Modifier.fillMaxWidth(), onClick = onNext) {
                        Eyebrow("Up next")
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
                        Eyebrow(article.category)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            article.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            listOfNotNull(
                                "${article.readMinutes} min read",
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
                            title = "Text not bundled yet",
                            body = "This article's text isn't included in this build. " +
                                "Your saved state and place in the path are kept.",
                        )
                    }
                } else {
                    if (body.summary.isNotBlank()) {
                        item {
                            GlassCard(Modifier.fillMaxWidth(), strong = true) {
                                Eyebrow("Key takeaway")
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
                            Eyebrow("Next in your path")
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
                                        "${nextArticle.readMinutes} min read · ${nextArticle.category}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Aurora.TextMuted,
                                    )
                                }
                                Icon(
                                    Icons.Filled.KeyboardArrowRight,
                                    contentDescription = "Open next article: ${nextArticle.title}",
                                    tint = Aurora.Mint,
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
                            category = "Short guide",
                            large = true,
                            coverPath = guide.coverPath,
                        )
                    }
                }
                item {
                    Column {
                        Eyebrow("Short guide")
                        Spacer(Modifier.height(8.dp))
                        Text(
                            guide.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Aurora.TextPrimary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            listOfNotNull(
                                "${guide.readMinutes} min read",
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
                            title = "Text not bundled yet",
                            body = "This guide's text isn't included in this build. " +
                                "Your saved state is kept.",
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
                .background(Brush.horizontalGradient(listOf(Aurora.Teal, Aurora.Mint))),
        )
    }
}

// ---------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------

/** Sentence-case quiet label — one label style across the lane. */
@Composable
private fun Eyebrow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = Aurora.TextMuted,
    )
}

@Composable
private fun SegmentedControl(
    segment: LibrarySegment,
    counts: Map<LibrarySegment, Int>,
    onSelect: (LibrarySegment) -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Aurora.GlassFill)
            .border(1.dp, Aurora.GlassBorder, shape)
            .padding(4.dp),
    ) {
        LibrarySegment.entries.forEach { entry ->
            val isSelected = entry == segment
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(if (isSelected) Aurora.Teal else Color.Transparent)
                    .clickable { onSelect(entry) }
                    .semantics {
                        selected = isSelected
                        contentDescription = "${entry.label} tab, ${counts[entry] ?: 0} items"
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    entry.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) Aurora.Ink else Aurora.TextMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CurriculumCard(
    path: CurriculumPath,
    progress: PathProgress,
    verb: String,
    footer: String,
    nextTitle: String?,
    onClick: (() -> Unit)?,
) {
    GlassCard(Modifier.fillMaxWidth(), strong = true, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("Your path · ordered for your goal")
            Spacer(Modifier.weight(1f))
            Text(
                "${progress.done} of ${progress.total} $verb",
                style = MaterialTheme.typography.labelMedium,
                color = Aurora.TextMuted,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            path.title,
            style = MaterialTheme.typography.headlineMedium,
            color = Aurora.TextPrimary,
        )
        Spacer(Modifier.height(12.dp))
        // Path steps: one dot per item, filled as you finish them.
        if (progress.total in 1..16) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(progress.total) { step ->
                    Box(
                        Modifier
                            .size(if (step == progress.done) 12.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    step < progress.done -> Aurora.Mint
                                    step == progress.done -> Aurora.Teal
                                    else -> Aurora.GlassBorder
                                },
                            ),
                    )
                }
            }
        } else {
            ProgressBar(
                fraction = progress.fraction,
                contentDescription =
                    "${progress.done} of ${progress.total} $verb in ${path.title}",
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            when {
                progress.isComplete -> "Path complete — revisit any time"
                nextTitle != null -> "Next: $nextTitle"
                else -> footer
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Aurora.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (nextTitle != null && !progress.isComplete) {
            Spacer(Modifier.height(8.dp))
            Text(
                footer,
                style = MaterialTheme.typography.bodyMedium,
                color = Aurora.TextMuted,
            )
        }
    }
}

@Composable
private fun ResumeCard(
    title: String,
    meta: String,
    progress: Float,
    onClick: () -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GradientArtTile(
                icon = Icons.Filled.PlayArrow,
                seed = title.hashCode(),
                modifier = Modifier.size(48.dp),
                iconSize = 24.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Eyebrow("Continue where you left off")
                Spacer(Modifier.height(8.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Aurora.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "$meta · ${(progress * 100).roundToInt()}% done",
                    style = MaterialTheme.typography.bodySmall,
                    color = Aurora.TextMuted,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        ProgressBar(
            fraction = progress,
            contentDescription = "${(progress * 100).roundToInt()} percent done, resume $title",
        )
    }
}

@Composable
private fun LibraryRow(row: LibraryRowUi) {
    GlassCard(
        Modifier.fillMaxWidth(),
        onClick = row.onClick,
        contentPadding = 16.dp,
        cornerRadius = AuroraRadius.Lg,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverTile(row.title, row.category, large = false, coverPath = row.coverPath)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    row.title,
                    style = MaterialTheme.typography.titleSmall,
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
                            color = Aurora.Mint,
                        )
                    }
                }
            }
            if (row.sizeMb != null || row.download != null) {
                Spacer(Modifier.width(8.dp))
                DownloadBadge(row.download, row.sizeMb)
            }
            IconButton(onClick = row.onToggleSaved) {
                Icon(
                    Icons.Filled.Bookmark,
                    contentDescription = if (row.saved) {
                        "Remove ${row.title} from saved"
                    } else {
                        "Save ${row.title}"
                    },
                    tint = if (row.saved) Aurora.Mint else Aurora.TextMuted,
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
                    tint = Aurora.Mint,
                    modifier = Modifier.size(20.dp),
                )
                Text("Saved", style = MaterialTheme.typography.labelMedium, color = Aurora.Mint)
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
                    color = Aurora.Mint,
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
        GlassIconButton(Icons.Filled.ArrowBack, "Back", Aurora.TextPrimary, onBack)
        Spacer(Modifier.weight(1f))
        GlassIconButton(
            Icons.Filled.Bookmark,
            if (saved) "Remove $saveTitle from saved" else "Save $saveTitle",
            if (saved) Aurora.Mint else Aurora.TextMuted,
            onToggleSaved,
        )
    }
}

@Composable
private fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Aurora.GlassFill)
            .border(1.dp, Aurora.GlassBorder, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = contentDescription, tint = tint)
        }
    }
}

@Composable
private fun ActionChip(
    text: String,
    icon: ImageVector?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) Aurora.Teal else Aurora.GlassFill)
            .border(1.dp, if (selected) Aurora.Mint else Aurora.GlassBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) Aurora.Ink else Aurora.Mint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Aurora.Ink else Aurora.TextPrimary,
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
        Aurora.Teal to Aurora.Deep,
        Aurora.Deep to Aurora.Teal,
        Aurora.Teal to Aurora.Ink,
        Aurora.DeepSoft to Aurora.Teal,
    )
    val (start, end) = palettes[(title.hashCode() and Int.MAX_VALUE) % palettes.size]
    val shape = RoundedCornerShape(if (large) AuroraRadius.Lg else AuroraRadius.Sm)
    Box(
        modifier = Modifier
            .then(if (large) Modifier.fillMaxWidth().height(200.dp) else Modifier.size(56.dp))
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
                                    Aurora.Ink.copy(alpha = 0.72f),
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
                        .size(if (large) 52.dp else 28.dp)
                        .clip(CircleShape)
                        .background(Aurora.Ink.copy(alpha = 0.35f))
                        .border(1.dp, Aurora.TextPrimary.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = categoryIcon(category),
                        contentDescription = null,
                        tint = Aurora.TextPrimary,
                        modifier = Modifier.size(if (large) 28.dp else 16.dp),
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
