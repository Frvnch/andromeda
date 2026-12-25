package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.PersonFilmography
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.ResilientCardImage
import dev.couchplay.shared.ui.components.TvIconCircleButton
import dev.couchplay.shared.ui.components.rememberTopLockedTvBringIntoViewSpec
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors

private enum class PersonCreditTab {
    KNOWN_FOR,
    MOVIES,
    SERIES,
}

@Composable
fun PersonScreen(
    personNameFallback: String,
    personProfileFallback: String?,
    filmography: PersonFilmography?,
    loading: Boolean,
    onSelectItem: (MediaItem) -> Unit,
    onBack: () -> Unit,
    topStartInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    var activeTab by remember(filmography?.id) { mutableStateOf(PersonCreditTab.KNOWN_FOR) }
    var bioExpanded by remember(filmography?.id) { mutableStateOf(false) }

    val firstTabFocus = remember { FocusRequester() }
    LaunchedEffect(filmography?.id, loading) {
        if (!loading && filmography != null) {
            runCatching { firstTabFocus.requestFocus() }
        }
    }

    val displayName = filmography?.name?.ifBlank { personNameFallback } ?: personNameFallback
    val displayProfile = filmography?.profileUrl ?: personProfileFallback
    val activeItems = remember(filmography, activeTab) {
        when (activeTab) {
            PersonCreditTab.KNOWN_FOR -> filmography?.knownFor.orEmpty()
            PersonCreditTab.MOVIES -> filmography?.movies.orEmpty()
            PersonCreditTab.SERIES -> filmography?.series.orEmpty()
        }
    }

    val topBackdropBrush = remember {
        Brush.verticalGradient(
            0.0f to CouchColors.SurfaceElevated,
            0.42f to CouchColors.BgDeep,
            1.0f to CouchColors.BgVoid,
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(topBackdropBrush),
    ) {
        val horizontalPad = 48.dp
        val contentWidth = (maxWidth - horizontalPad * 2).coerceAtLeast(320.dp)
        val cardGap = 14.dp
        val targetCardWidth = 144.dp
        val columns = ((contentWidth + cardGap) / (targetCardWidth + cardGap))
            .toInt()
            .coerceIn(3, 9)
        val rows = remember(activeItems, columns) {
            activeItems.chunked(columns)
        }

        val personListState = rememberLazyListState()
        dev.couchplay.shared.ui.components.ProvideTopLockedTvBringIntoViewSpec(
            isAtTop = { personListState.firstVisibleItemIndex == 0 && personListState.firstVisibleItemScrollOffset == 0 },
        ) {
        LazyColumn(
            state = personListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = horizontalPad,
                end = horizontalPad,
                top = 74.dp,
                bottom = 56.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Person Header (Portrait + Name + Bio + Metadata)
            item(key = "person_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .height(164.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CouchColors.SurfaceElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (!displayProfile.isNullOrBlank()) {
                            ResilientCardImage(
                                url = displayProfile,
                                contentDescription = displayName,
                                tvWidthPx = 240,
                                tvHeightPx = 328,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                                color = CouchColors.TextSecondary,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 780.dp),
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = CouchColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        if (filmography != null) {
                            val metaParts = buildList {
                                val dept = localizedDepartment(filmography.knownForDepartment, strings.isFrench)
                                if (dept.isNotBlank()) add(dept)
                                filmography.birthday?.let { dob ->
                                    add(if (strings.isFrench) "Né(e) le $dob" else "Born $dob")
                                }
                                filmography.placeOfBirth?.let { place -> add(place) }
                                if (filmography.movies.isNotEmpty()) {
                                    add("${filmography.movies.size} ${if (strings.isFrench) "films" else "films"}")
                                }
                                if (filmography.series.isNotEmpty()) {
                                    add("${filmography.series.size} ${if (strings.isFrench) "séries" else "series"}")
                                }
                            }
                            if (metaParts.isNotEmpty()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = metaParts.joinToString("  ·  "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CouchColors.TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (filmography.biography.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = filmography.biography,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CouchColors.TextSecondary.copy(alpha = 0.88f),
                                    maxLines = if (bioExpanded) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (filmography.biography.length > 220) {
                                    Spacer(Modifier.height(6.dp))
                                    FocusableSurface(
                                        onClick = { bioExpanded = !bioExpanded },
                                        shape = RoundedCornerShape(8.dp),
                                        containerColor = Color.Transparent,
                                        focusedContainerColor = Color(0x28FFFFFF),
                                        scaleOnFocus = 1.04f,
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (bioExpanded) strings.personBioLess else strings.personBioMore,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = CouchColors.TextPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Tabs: Known for | Movies | Series
            item(key = "person_tabs") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PersonTabItem(
                        label = strings.personTabKnownFor,
                        selected = activeTab == PersonCreditTab.KNOWN_FOR,
                        modifier = Modifier.focusRequester(firstTabFocus),
                        onClick = { activeTab = PersonCreditTab.KNOWN_FOR },
                    )
                    if ((filmography?.movies?.size ?: 0) > 0) {
                        PersonTabItem(
                            label = "${strings.personTabMovies} (${filmography?.movies?.size ?: 0})",
                            selected = activeTab == PersonCreditTab.MOVIES,
                            onClick = { activeTab = PersonCreditTab.MOVIES },
                        )
                    }
                    if ((filmography?.series?.size ?: 0) > 0) {
                        PersonTabItem(
                            label = "${strings.personTabSeries} (${filmography?.series?.size ?: 0})",
                            selected = activeTab == PersonCreditTab.SERIES,
                            onClick = { activeTab = PersonCreditTab.SERIES },
                        )
                    }
                }
            }

            if (loading && filmography == null) {
                item(key = "person_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = Color.White.copy(alpha = 0.78f),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            } else if (activeItems.isEmpty()) {
                item(key = "person_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = strings.personNoCredits,
                            style = MaterialTheme.typography.bodyLarge,
                            color = CouchColors.TextMuted,
                        )
                    }
                }
            } else {
                items(
                    items = rows,
                    key = { row -> row.joinToString("_") { "${it.type}:${it.canonicalKey()}" } },
                ) { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(cardGap),
                    ) {
                        rowItems.forEach { credit ->
                            PersonPosterCard(
                                item = credit,
                                onClick = { onSelectItem(credit) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        }

        // Top-left floating circular Back button
        val isTv = dev.couchplay.shared.ui.components.LocalIsTvDevice.current
        TvIconCircleButton(
            icon = AndromedaIcons.BackArrow,
            contentDescription = strings.backBtn,
            onClick = onBack,
            sizeDp = if (isTv) 44 else 40,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    start = if (isTv) 48.dp else 32.dp + topStartInset,
                    top = if (isTv) 28.dp else 16.dp,
                ),
        )
    }
}

@Composable
private fun PersonTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        containerColor = Color.Transparent,
        focusedContainerColor = Color(0x1EFFFFFF),
        scaleOnFocus = 1.04f,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) CouchColors.TextPrimary else CouchColors.TextMuted,
            )
            Spacer(Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .width(if (selected) 36.dp else 0.dp)
                    .height(2.dp)
                    .background(if (selected) dev.couchplay.shared.ui.theme.LocalAndromedaAccent.current.primary else Color.Transparent),
            )
        }
    }
}

@Composable
private fun PersonPosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        FocusableSurface(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            containerColor = CouchColors.SurfaceDark,
            focusedContainerColor = CouchColors.SurfaceElevated,
            scaleOnFocus = 1.05f,
            recomposeContentOnFocus = false,
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val poster = item.posterUrl
                if (!poster.isNullOrBlank()) {
                    ResilientCardImage(
                        url = poster,
                        contentDescription = item.title,
                        tvWidthPx = 342,
                        tvHeightPx = 513,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = CouchColors.TextMuted,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = CouchColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        item.year?.let { yr ->
            Text(
                text = yr.toString(),
                fontSize = 11.sp,
                color = CouchColors.TextMuted,
                maxLines = 1,
            )
        }
    }
}

private fun localizedDepartment(raw: String, isFrench: Boolean): String {
    if (!isFrench) return raw
    return when (raw.lowercase()) {
        "acting" -> "Acteur / Actrice"
        "directing" -> "Réalisation"
        "writing" -> "Scénario"
        "production" -> "Production"
        "creator" -> "Créateur"
        else -> raw
    }
}
