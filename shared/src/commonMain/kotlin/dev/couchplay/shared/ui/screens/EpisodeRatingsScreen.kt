package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.cloud.SeriesGraphAttribution
import dev.couchplay.shared.data.cloud.SeriesGraphEpisodeRating
import dev.couchplay.shared.data.cloud.SeriesGraphShowRatings
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.ShowProgressResolver
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalWatchedIndex
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.components.rememberOptimizedImageModel
import dev.couchplay.shared.ui.i18n.AppStrings
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

private data class RatingTierStyle(
    val background: Color,
    val foreground: Color,
    val label: (AppStrings) -> String,
    val rangeText: String,
)

private val RATING_TIERS = listOf(
    RatingTierStyle(
        background = Color(0xFF186A3B),
        foreground = Color.White,
        label = { it.ratingTierAwesome },
        rangeText = "≥ 9.0",
    ),
    RatingTierStyle(
        background = Color(0xFF2BB656),
        foreground = Color(0xFF0D1117),
        label = { it.ratingTierGreat },
        rangeText = "8.0–8.9",
    ),
    RatingTierStyle(
        background = Color(0xFFF5CE3D),
        foreground = Color(0xFF0D1117),
        label = { it.ratingTierGood },
        rangeText = "7.0–7.9",
    ),
    RatingTierStyle(
        background = Color(0xFFEE9214),
        foreground = Color(0xFF0D1117),
        label = { it.ratingTierAverage },
        rangeText = "6.0–6.9",
    ),
    RatingTierStyle(
        background = Color(0xFFE5473C),
        foreground = Color.White,
        label = { it.ratingTierBad },
        rangeText = "5.0–5.9",
    ),
    RatingTierStyle(
        background = Color(0xFF62336B),
        foreground = Color.White,
        label = { it.ratingTierGarbage },
        rangeText = "< 5.0",
    ),
)

private val UNRATED_TILE_BG = Color(0xFFBDBDBD)
private val UNRATED_TILE_FG = Color(0xFF1A1D24)

private fun tierStyleForRating(rating: Double): RatingTierStyle = when {
    rating >= 9.0 -> RATING_TIERS[0]
    rating >= 8.0 -> RATING_TIERS[1]
    rating >= 7.0 -> RATING_TIERS[2]
    rating >= 6.0 -> RATING_TIERS[3]
    rating >= 5.0 -> RATING_TIERS[4]
    else -> RATING_TIERS[5]
}

private fun formatOneDecimal(value: Double): String {
    val roundedTenths = round(value * 10.0).toInt()
    val whole = roundedTenths / 10
    val frac = abs(roundedTenths % 10)
    return "$whole.$frac"
}

private fun formatVoteCount(votes: Int, isFrench: Boolean): String {
    val raw = votes.coerceAtLeast(0).toString()
    if (raw.length <= 3) return raw
    val sep = if (isFrench) "\u00A0" else ","
    val sb = StringBuilder(raw.length + raw.length / 3)
    var rem = raw.length % 3
    if (rem == 0) rem = 3
    sb.append(raw, 0, rem)
    var i = rem
    while (i < raw.length) {
        sb.append(sep)
        sb.append(raw, i, i + 3)
        i += 3
    }
    return sb.toString()
}

private data class HeatmapSeasonColumn(
    val seasonNumber: Int,
    val episodesByNumber: Map<Int, Episode>,
    val averageRating: Double?,
)

private data class InspectedEpisodeInfo(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episode: Episode,
    val rating: SeriesGraphEpisodeRating?,
    val isWatched: Boolean,
    val isUnaired: Boolean,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun EpisodeRatingsScreen(
    detail: MediaDetail,
    ratings: SeriesGraphShowRatings?,
    loading: Boolean,
    allProgress: List<WatchProgress> = emptyList(),
    onPlayEpisode: (season: Int, episode: Int, episodeTitle: String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onBack: () -> Unit,
    topStartInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val watchedIndex = LocalWatchedIndex.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val progressResolution = remember(detail, allProgress, watchedIndex) {
        ShowProgressResolver.resolve(
            detail = detail,
            allProgress = allProgress,
            watchedIndex = watchedIndex,
        )
    }

    // Build regular season columns (strictly exclude Season 0 / Specials)
    val seasonColumns: List<HeatmapSeasonColumn> = remember(detail.seasons, ratings) {
        val regularTmdbSeasons = detail.seasons
            .filter { it.number > 0 && it.episodes.isNotEmpty() }
            .sortedBy { it.number }

        if (regularTmdbSeasons.isNotEmpty()) {
            regularTmdbSeasons.map { season ->
                val epMap = season.episodes
                    .filter { it.episode > 0 }
                    .associateBy { it.episode }
                val ratedValues = epMap.keys.mapNotNull { epNum ->
                    ratings?.ratingFor(season.number, epNum)?.rating
                }
                val avg = if (ratedValues.isNotEmpty()) ratedValues.average() else null
                HeatmapSeasonColumn(
                    seasonNumber = season.number,
                    episodesByNumber = epMap,
                    averageRating = avg,
                )
            }
        } else {
            val grouped = ratings?.episodes.orEmpty()
                .filter { it.season > 0 && it.episode > 0 }
                .groupBy { it.season }
                .entries
                .sortedBy { it.key }
            grouped.map { (seasonNum, ratedEps) ->
                val epMap = ratedEps.associate { ep ->
                    ep.episode to Episode(
                        id = "sg_${seasonNum}_${ep.episode}",
                        season = seasonNum,
                        episode = ep.episode,
                        title = "${strings.episodeLabel} ${ep.episode}",
                    )
                }
                val avg = if (ratedEps.isNotEmpty()) ratedEps.map { it.rating }.average() else null
                HeatmapSeasonColumn(
                    seasonNumber = seasonNum,
                    episodesByNumber = epMap,
                    averageRating = avg,
                )
            }
        }
    }

    val maxEpisodeNumber = remember(seasonColumns) {
        seasonColumns.maxOfOrNull { col -> col.episodesByNumber.keys.maxOrNull() ?: 0 } ?: 0
    }

    val backBtnFocus = remember { FocusRequester() }
    val cellFocusRequesters = remember(detail.item.canonicalKey(), seasonColumns.size, maxEpisodeNumber) {
        HashMap<Long, FocusRequester>()
    }

    fun cellFocusKey(colIdx: Int, epNum: Int): Long =
        (colIdx.toLong() shl 32) or (epNum.toLong() and 0xFFFFFFFFL)

    fun requesterFor(colIdx: Int, epNum: Int): FocusRequester =
        cellFocusRequesters.getOrPut(cellFocusKey(colIdx, epNum)) { FocusRequester() }

    val initialCoord = remember(seasonColumns, progressResolution) {
        if (seasonColumns.isEmpty()) {
            null
        } else {
            val targetCol = seasonColumns.indexOfFirst { it.seasonNumber == progressResolution.activeSeasonNumber }
                .takeIf { it >= 0 } ?: 0
            val col = seasonColumns[targetCol]
            val targetEp = progressResolution.targetEpisode.takeIf { it in col.episodesByNumber }
                ?: col.episodesByNumber.keys.minOrNull()
            if (targetEp != null) targetCol to targetEp else null
        }
    }

    var inspectedCoord by remember(detail.item.canonicalKey(), seasonColumns.size) {
        mutableStateOf(initialCoord)
    }

    val inspectedInfo: InspectedEpisodeInfo? = remember(inspectedCoord, seasonColumns, ratings, progressResolution) {
        val (cIdx, epNum) = inspectedCoord ?: return@remember null
        val col = seasonColumns.getOrNull(cIdx) ?: return@remember null
        val ep = col.episodesByNumber[epNum] ?: return@remember null
        val sgRating = ratings?.ratingFor(col.seasonNumber, epNum)
        val watched = EpisodeKey(col.seasonNumber, epNum) in progressResolution.watchedEpisodeKeys
        val unaired = ShowProgressResolver.isEpisodeUnaired(ep.released)
        InspectedEpisodeInfo(
            seasonNumber = col.seasonNumber,
            episodeNumber = epNum,
            episode = ep,
            rating = sgRating,
            isWatched = watched,
            isUnaired = unaired,
        )
    }

    val gridHScroll = rememberScrollState()
    val gridVScroll = rememberScrollState()

    val cellWidth = 64.dp
    val cellHeight = 36.dp
    val cellGap = 6.dp
    val leftLabelWidth = 54.dp

    val cellStepXPx = with(density) { (cellWidth + cellGap).toPx() }
    val cellStepYPx = with(density) { (cellHeight + cellGap).toPx() }
    var viewportWidthPx by remember { mutableStateOf(0f) }
    var viewportHeightPx by remember { mutableStateOf(0f) }

    fun smoothCenterCell(colIdx: Int, epNum: Int) {
        scope.launch {
            if (viewportWidthPx > 0f) {
                val cellCenterX = colIdx * cellStepXPx + cellStepXPx * 0.5f
                val targetX = (cellCenterX - viewportWidthPx * 0.5f)
                    .toInt()
                    .coerceIn(0, gridHScroll.maxValue)
                gridHScroll.animateScrollTo(targetX)
            }
        }
        scope.launch {
            if (viewportHeightPx > 0f) {
                val rowIdx = (epNum - 1).coerceAtLeast(0)
                val cellCenterY = rowIdx * cellStepYPx + cellStepYPx * 0.5f
                val targetY = (cellCenterY - viewportHeightPx * 0.5f)
                    .toInt()
                    .coerceIn(0, gridVScroll.maxValue)
                gridVScroll.animateScrollTo(targetY)
            }
        }
    }

    fun moveFocus2D(colIdx: Int, epNum: Int, key: Key): Boolean {
        if (seasonColumns.isEmpty()) return false
        when (key) {
            Key.DirectionUp -> {
                val col = seasonColumns[colIdx]
                for (r in (epNum - 1) downTo 1) {
                    if (r in col.episodesByNumber) {
                        runCatching { requesterFor(colIdx, r).requestFocus() }
                        return true
                    }
                }
                runCatching { backBtnFocus.requestFocus() }
                return true
            }
            Key.DirectionDown -> {
                val col = seasonColumns[colIdx]
                for (r in (epNum + 1)..maxEpisodeNumber) {
                    if (r in col.episodesByNumber) {
                        runCatching { requesterFor(colIdx, r).requestFocus() }
                        return true
                    }
                }
                return true // Stay cleanly on bottom row
            }
            Key.DirectionRight -> {
                for (c in (colIdx + 1)..seasonColumns.lastIndex) {
                    val col = seasonColumns[c]
                    if (col.episodesByNumber.isEmpty()) continue
                    val nextEp = if (epNum in col.episodesByNumber) {
                        epNum
                    } else {
                        col.episodesByNumber.keys.minByOrNull { abs(it - epNum) }
                    }
                    if (nextEp != null) {
                        runCatching { requesterFor(c, nextEp).requestFocus() }
                        return true
                    }
                }
                return true
            }
            Key.DirectionLeft -> {
                for (c in (colIdx - 1) downTo 0) {
                    val col = seasonColumns[c]
                    if (col.episodesByNumber.isEmpty()) continue
                    val prevEp = if (epNum in col.episodesByNumber) {
                        epNum
                    } else {
                        col.episodesByNumber.keys.minByOrNull { abs(it - epNum) }
                    }
                    if (prevEp != null) {
                        runCatching { requesterFor(c, prevEp).requestFocus() }
                        return true
                    }
                }
                return true
            }
            else -> return false
        }
    }

    // Focus the initial active episode cell once the matrix renders (or Back button if empty)
    LaunchedEffect(detail.item.canonicalKey(), loading, initialCoord) {
        if (loading) return@LaunchedEffect
        withFrameNanos { }
        delay(35L)
        if (initialCoord != null) {
            inspectedCoord = initialCoord
            val req = requesterFor(initialCoord.first, initialCoord.second)
            runCatching { req.requestFocus() }
            smoothCenterCell(initialCoord.first, initialCoord.second)
        } else {
            runCatching { backBtnFocus.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CouchColors.BgVoid)
            .padding(
                start = 32.dp + topStartInset,
                end = 32.dp,
                top = 18.dp,
                bottom = 18.dp,
            ),
    ) {
        // ── Top Header: Back + Title + Series Graph Attribution ──────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TvIconCircleButton(
                icon = AndromedaIcons.BackArrow,
                contentDescription = strings.backBtn,
                onClick = onBack,
                sizeDp = 40,
                modifier = Modifier
                    .focusRequester(backBtnFocus)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                            val target = inspectedCoord ?: initialCoord
                            if (target != null) {
                                runCatching { requesterFor(target.first, target.second).requestFocus() }
                                true
                            } else {
                                false
                            }
                        } else {
                            false
                        }
                    },
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.episodeRatingsTitle.uppercase(),
                    color = CouchColors.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    maxLines = 1,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = detail.item.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = CouchColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val overallRating = ratings?.showRating
                    if (overallRating != null && overallRating > 0.0) {
                        val overallTier = tierStyleForRating(overallRating)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(overallTier.background)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = overallTier.foreground,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = formatOneDecimal(overallRating),
                                color = overallTier.foreground,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
            }

            // Required Series Graph attribution (non-focus-trapping on Android TV)
            val attribution = ratings?.attribution
            if (attribution != null && !ratings.notFound) {
                SeriesGraphAttributionBadge(
                    attribution = attribution,
                    isTv = isTv,
                    poweredByLabel = strings.ratingsPoweredBy,
                    onClick = {
                        if (attribution.url.isNotBlank()) {
                            onOpenExternalUrl(attribution.url)
                        }
                    },
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── 6-Tier Color Legend Row ──────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (tier in RATING_TIERS) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xFF14161F))
                        .border(0.75.dp, Color(0x18FFFFFF), RoundedCornerShape(7.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 14.dp, height = 14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(tier.background),
                    )
                    Text(
                        text = tier.label(strings),
                        color = CouchColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = tier.rangeText,
                        color = CouchColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // ── Fixed-Height Episode Inspection Strip (Zero Layout Shift) ────────
        EpisodeInspectionStrip(
            info = inspectedInfo,
            isTv = isTv,
            strings = strings,
        )

        Spacer(Modifier.height(12.dp))

        // ── Main Content: Loading / Empty / Heatmap Matrix ───────────────────
        when {
            loading -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = Color.White.copy(alpha = 0.82f),
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = strings.ratingsLoadingLabel,
                            color = CouchColors.TextSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            seasonColumns.isEmpty() || maxEpisodeNumber <= 0 -> {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF14161F))
                            .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(16.dp))
                            .padding(horizontal = 28.dp, vertical = 22.dp),
                    ) {
                        Text(
                            text = strings.ratingsEmptyTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = CouchColors.TextPrimary,
                        )
                        Text(
                            text = strings.ratingsEmptyBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = CouchColors.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            else -> {
                if (ratings == null || ratings.notFound || ratings.episodes.isEmpty()) {
                    Text(
                        text = "${strings.ratingsEmptyTitle} — ${strings.ratingsEmptyBody}",
                        color = CouchColors.TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF101219))
                        .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    // ── Sticky Top Header Row: S1, S2, S3, ... ───────────────
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.width(leftLabelWidth))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clipToBounds(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(cellGap),
                                modifier = Modifier
                                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                                    .graphicsLayer { translationX = -gridHScroll.value.toFloat() },
                            ) {
                                for (col in seasonColumns) {
                                    Box(
                                        modifier = Modifier.width(cellWidth),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "S${col.seasonNumber}",
                                            color = CouchColors.TextSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // ── Middle Area: Sticky Left E1..En + Scrollable Grid ────
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        // Sticky left episode labels (E1..En)
                        Box(
                            modifier = Modifier
                                .width(leftLabelWidth)
                                .fillMaxHeight()
                                .clipToBounds(),
                            contentAlignment = Alignment.TopStart,
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(cellGap),
                                modifier = Modifier
                                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                    .graphicsLayer { translationY = -gridVScroll.value.toFloat() },
                            ) {
                                for (epNum in 1..maxEpisodeNumber) {
                                    Box(
                                        modifier = Modifier
                                            .width(leftLabelWidth)
                                            .height(cellHeight),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Text(
                                            text = "E$epNum",
                                            color = CouchColors.TextMuted,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }

                        // Scrollable 2D Heatmap Matrix
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            viewportWidthPx = with(density) { maxWidth.toPx() }
                            viewportHeightPx = with(density) { maxHeight.toPx() }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(gridVScroll)
                                    .horizontalScroll(gridHScroll),
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(cellGap),
                                    modifier = Modifier.padding(end = 12.dp, bottom = 8.dp),
                                ) {
                                    for (epNum in 1..maxEpisodeNumber) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(cellGap),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            for (colIdx in seasonColumns.indices) {
                                                val col = seasonColumns[colIdx]
                                                val ep = col.episodesByNumber[epNum]
                                                if (ep == null) {
                                                    // Shorter season: blank, non-focusable cell
                                                    Spacer(Modifier.size(cellWidth, cellHeight))
                                                } else {
                                                    val ratingEntry = ratings?.ratingFor(col.seasonNumber, epNum)
                                                    val tileBg = ratingEntry?.let { tierStyleForRating(it.rating).background }
                                                        ?: UNRATED_TILE_BG
                                                    val tileFg = ratingEntry?.let { tierStyleForRating(it.rating).foreground }
                                                        ?: UNRATED_TILE_FG
                                                    val tileLabel = ratingEntry?.let { formatOneDecimal(it.rating) } ?: "?"
                                                    val isUnaired = ShowProgressResolver.isEpisodeUnaired(ep.released)
                                                    val cellReq = requesterFor(colIdx, epNum)

                                                    FocusableSurface(
                                                        onClick = {
                                                            inspectedCoord = colIdx to epNum
                                                            if (!isUnaired) {
                                                                onPlayEpisode(col.seasonNumber, epNum, ep.title)
                                                            }
                                                        },
                                                        shape = RoundedCornerShape(6.dp),
                                                        containerColor = tileBg,
                                                        focusedContainerColor = tileBg,
                                                        border = BorderStroke(0.5.dp, Color.Black.copy(alpha = 0.20f)),
                                                        focusedBorder = BorderStroke(2.5.dp, Color.White),
                                                        scaleOnFocus = if (isTv) 1.06f else 1.05f,
                                                        recomposeContentOnFocus = false,
                                                        onFocusedChange = { focused ->
                                                            if (focused) {
                                                                inspectedCoord = colIdx to epNum
                                                                smoothCenterCell(colIdx, epNum)
                                                            }
                                                        },
                                                        modifier = Modifier
                                                            .size(cellWidth, cellHeight)
                                                            .focusRequester(cellReq)
                                                            .pointerInput(colIdx, epNum) {
                                                                awaitPointerEventScope {
                                                                    while (true) {
                                                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                                                        if (event.type == PointerEventType.Enter) {
                                                                            inspectedCoord = colIdx to epNum
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                            .onPreviewKeyEvent { ev ->
                                                                if (ev.type == KeyEventType.KeyDown) {
                                                                    moveFocus2D(colIdx, epNum, ev.key)
                                                                } else {
                                                                    false
                                                                }
                                                            },
                                                    ) {
                                                        Text(
                                                            text = tileLabel,
                                                            color = tileFg,
                                                            fontSize = 13.5.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            textAlign = TextAlign.Center,
                                                            maxLines = 1,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = Color(0x1CFFFFFF))
                    Spacer(Modifier.height(8.dp))

                    // ── Sticky Bottom AVG. / MOY. Row ────────────────────────
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.width(leftLabelWidth),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = strings.ratingsAvgLabel,
                                color = CouchColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clipToBounds(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(cellGap),
                                modifier = Modifier
                                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                                    .graphicsLayer { translationX = -gridHScroll.value.toFloat() },
                            ) {
                                for (col in seasonColumns) {
                                    val avg = col.averageRating
                                    val barColor = avg?.let { tierStyleForRating(it).background }
                                        ?: Color(0x38FFFFFF)
                                    Column(
                                        modifier = Modifier.width(cellWidth),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = avg?.let { formatOneDecimal(it) } ?: "—",
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(barColor),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── Horizontal Slider / Scrub Bar (shown when seasons overflow horizontally) ──
                    val maxHScroll = gridHScroll.maxValue
                    if (maxHScroll in 1 until Int.MAX_VALUE && seasonColumns.isNotEmpty()) {
                        val accentColor = LocalAndromedaAccent.current.primary
                        var sliderHovered by remember { mutableStateOf(false) }
                        var sliderDragging by remember { mutableStateOf(false) }

                        val firstVisibleIdx = if (cellStepXPx > 0f) {
                            (gridHScroll.value / cellStepXPx).toInt().coerceIn(0, seasonColumns.lastIndex)
                        } else {
                            0
                        }
                        val lastVisibleIdx = if (cellStepXPx > 0f && viewportWidthPx > 0f) {
                            ((gridHScroll.value + viewportWidthPx) / cellStepXPx - 0.1f)
                                .toInt()
                                .coerceIn(firstVisibleIdx, seasonColumns.lastIndex)
                        } else {
                            seasonColumns.lastIndex
                        }
                        val rangeLabel = if (firstVisibleIdx == lastVisibleIdx) {
                            "S${seasonColumns[firstVisibleIdx].seasonNumber}"
                        } else {
                            "S${seasonColumns[firstVisibleIdx].seasonNumber}–${seasonColumns[lastVisibleIdx].seasonNumber}"
                        }

                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.width(leftLabelWidth),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = rangeLabel,
                                    color = CouchColors.TextMuted,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Clip,
                                )
                            }
                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .then(
                                        if (isTv) {
                                            Modifier.focusProperties { canFocus = false }
                                        } else {
                                            Modifier
                                        },
                                    ),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                val trackWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                                val totalContentPx = (viewportWidthPx + maxHScroll.toFloat()).coerceAtLeast(trackWidthPx)
                                val thumbFraction = (viewportWidthPx / totalContentPx).coerceIn(0.14f, 0.85f)
                                val minThumbPx = with(density) { 44.dp.toPx() }
                                val thumbWidthPx = (trackWidthPx * thumbFraction)
                                    .coerceAtLeast(minThumbPx)
                                    .coerceAtMost(trackWidthPx)
                                val travelPx = (trackWidthPx - thumbWidthPx).coerceAtLeast(1f)
                                val scrollFraction = (gridHScroll.value.toFloat() / maxHScroll.toFloat()).coerceIn(0f, 1f)
                                val thumbOffsetPx = (scrollFraction * travelPx).roundToInt()
                                val thumbWidthDp = with(density) { thumbWidthPx.toDp() }
                                val barActive = !isTv && (sliderHovered || sliderDragging)

                                val trackInteractiveModifier = if (isTv) {
                                    Modifier
                                } else {
                                    Modifier
                                        .pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val ev = awaitPointerEvent(PointerEventPass.Main)
                                                    when (ev.type) {
                                                        PointerEventType.Enter -> sliderHovered = true
                                                        PointerEventType.Exit -> sliderHovered = false
                                                        else -> Unit
                                                    }
                                                }
                                            }
                                        }
                                        .pointerInput(maxHScroll, trackWidthPx, thumbWidthPx) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()
                                                sliderDragging = true
                                                fun scrubToX(posX: Float) {
                                                    val frac = ((posX - thumbWidthPx * 0.5f) / travelPx).coerceIn(0f, 1f)
                                                    val target = (frac * maxHScroll).roundToInt().coerceIn(0, maxHScroll)
                                                    scope.launch { gridHScroll.scrollTo(target) }
                                                }
                                                scrubToX(down.position.x)
                                                try {
                                                    drag(down.id) { change ->
                                                        change.consume()
                                                        scrubToX(change.position.x)
                                                    }
                                                } finally {
                                                    sliderDragging = false
                                                }
                                            }
                                        }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(trackInteractiveModifier),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    // Full-width pill track
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color(0x22FFFFFF)),
                                    )
                                    // Draggable / live-synced thumb
                                    Box(
                                        modifier = Modifier
                                            .offset { IntOffset(thumbOffsetPx, 0) }
                                            .width(thumbWidthDp)
                                            .height(if (barActive) 8.dp else 6.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                if (barActive) accentColor else accentColor.copy(alpha = 0.85f),
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeInspectionStrip(
    info: InspectedEpisodeInfo?,
    isTv: Boolean,
    strings: AppStrings,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF14161F))
            .border(1.dp, Color(0x1CFFFFFF), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (info == null) {
            Text(
                text = strings.episodeRatingsTitle,
                color = CouchColors.TextMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
            return
        }

        val rating = info.rating
        val badgeBg = rating?.let { tierStyleForRating(it.rating).background } ?: UNRATED_TILE_BG
        val badgeFg = rating?.let { tierStyleForRating(it.rating).foreground } ?: UNRATED_TILE_FG

        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 38.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = rating?.let { formatOneDecimal(it.rating) } ?: "?",
                color = badgeFg,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "S${info.seasonNumber} E${info.episodeNumber}",
                    color = CouchColors.TextSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "—",
                    color = CouchColors.TextMuted,
                    fontSize = 13.5.sp,
                )
                Text(
                    text = info.episode.title,
                    color = CouchColors.TextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (info.isWatched) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = strings.badgeWatched,
                        tint = CouchColors.WatchedEmerald,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.height(3.dp))

            val metaParts = buildList {
                val airDate = info.episode.released?.trim()?.take(10)?.takeIf { it.isNotBlank() }
                if (airDate != null) {
                    add(dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(airDate, strings.isFrench))
                }
                if (rating != null) {
                    val vLabel = if (rating.votes == 1) strings.ratingsVotesSingular else strings.ratingsVotesPlural
                    add("${formatVoteCount(rating.votes, strings.isFrench)} $vLabel")
                } else {
                    add(strings.ratingsUnratedLabel)
                }
                add(
                    when {
                        info.isUnaired -> strings.ratingsUpcomingEpisode
                        isTv -> strings.ratingsPressOkToPlay
                        else -> strings.ratingsClickToPlay
                    },
                )
            }
            Text(
                text = metaParts.joinToString("  ·  "),
                color = CouchColors.TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SeriesGraphAttributionBadge(
    attribution: SeriesGraphAttribution,
    isTv: Boolean,
    poweredByLabel: String,
    onClick: () -> Unit,
) {
    val pillModifier = Modifier
        .clip(RoundedCornerShape(10.dp))
        .background(Color(0xFF14161F))
        .border(0.75.dp, Color(0x24FFFFFF), RoundedCornerShape(10.dp))
        .then(
            if (isTv) {
                Modifier.focusProperties { canFocus = false }
            } else {
                Modifier.clickable(onClick = onClick)
            },
        )
        .padding(horizontal = 11.dp, vertical = 7.dp)

    Row(
        modifier = pillModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(
            text = poweredByLabel,
            color = CouchColors.TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )
        if (attribution.icon.isNotBlank()) {
            val iconModel = rememberOptimizedImageModel(attribution.icon, tvWidthPx = 48, tvHeightPx = 48)
            AsyncImage(
                model = iconModel,
                contentDescription = attribution.text,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = attribution.text.ifBlank { "Series Graph" },
            color = CouchColors.TextPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
        )
        if (!isTv && attribution.url.isNotBlank()) {
            Icon(
                imageVector = Icons.Rounded.OpenInNew,
                contentDescription = null,
                tint = CouchColors.TextMuted,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}
