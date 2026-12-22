package dev.couchplay.shared.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.resources.Res
import dev.couchplay.shared.resources.category_live
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Visual Content Categories Picker shared by Onboarding and Settings > General (SPEC §3 & §12.1).
 * Displays flagship backdrop artwork per category so users click/select cards to toggle them on/off.
 */
@Composable
fun CategoryThumbnailPicker(
    enabledCategories: Set<ContentCategory>,
    flagshipArtwork: Map<ContentCategory, String> = emptyMap(),
    onToggleCategory: (ContentCategory) -> Unit,
    liveSelected: Boolean? = null,
    onToggleLive: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val rows = ContentCategory.entries.chunked(if (liveSelected != null) 4 else 3)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        rows.forEachIndexed { index, rowCats ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowCats.forEach { cat ->
                    val selected = cat in enabledCategories
                    CategoryVisualCard(
                        category = cat,
                        label = strings.categoryLabel(cat),
                        artworkUrl = flagshipArtwork[cat] ?: defaultArtworkFor(cat),
                        selected = selected,
                        onClick = { onToggleCategory(cat) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (liveSelected != null && index == rows.lastIndex) {
                    CategoryVisualCard(
                        category = null,
                        label = strings.navLiveCreators,
                        artworkUrl = null,
                        artworkRes = Res.drawable.category_live,
                        selected = liveSelected,
                        onClick = onToggleLive,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryVisualCard(
    category: ContentCategory?,
    label: String,
    artworkUrl: String?,
    artworkRes: DrawableResource? = null,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (bgStart, bgEnd, icon) = category?.let(::categoryVisualStyle)
        ?: Triple(Color(0xFF28182E), Color(0xFF100B14), Icons.Rounded.Sensors)
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.aspectRatio(16f / 9f),
        shape = RoundedCornerShape(14.dp),
        containerColor = bgEnd,
        focusedContainerColor = bgStart,
        scaleOnFocus = 1.03f,
        recomposeContentOnFocus = false,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (artworkRes != null) {
                Image(
                    painter = painterResource(artworkRes),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    alpha = if (selected) 0.88f else 0.32f,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (!artworkUrl.isNullOrBlank()) {
                val model = rememberOptimizedImageModel(artworkUrl, tvWidthPx = 420, tvHeightPx = 236)
                AsyncImage(
                    model = model,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    alpha = if (selected) 0.85f else 0.32f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (selected) Color(0x70000000) else Color(0x99000000)),
            )

            // Top-right selection badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White else Color(0x55090A0E)),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = CouchColors.BgVoid,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) Color.White else CouchColors.TextMuted,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = label,
                    color = if (selected) Color.White else CouchColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun categoryVisualStyle(cat: ContentCategory): Triple<Color, Color, ImageVector> = when (cat) {
    ContentCategory.MOVIES -> Triple(Color(0xFF2B1C3D), Color(0xFF12101B), Icons.Rounded.Movie)
    ContentCategory.TV_SERIES -> Triple(Color(0xFF15293F), Color(0xFF0D141F), Icons.Rounded.Tv)
    ContentCategory.ANIME -> Triple(Color(0xFF3E1832), Color(0xFF170D19), Icons.Rounded.AutoAwesome)
    ContentCategory.DOCUMENTARY -> Triple(Color(0xFF14342B), Color(0xFF0C1814), Icons.Rounded.Public)
    ContentCategory.LIVE_SPORTS -> Triple(Color(0xFF42161B), Color(0xFF180C0E), Icons.Rounded.SportsHockey)
    ContentCategory.ANIMATION -> Triple(Color(0xFF1F2A4D), Color(0xFF0F1322), Icons.Rounded.LiveTv)
}

private fun defaultArtworkFor(cat: ContentCategory): String? = when (cat) {
    // Stable Metahub IMDb backdrops for flagship titles per category (overridden dynamically when live TMDB/AniList loads)
    ContentCategory.MOVIES -> "https://images.metahub.space/background/medium/tt15239678/img" // Dune: Part Two
    ContentCategory.TV_SERIES -> "https://images.metahub.space/background/medium/tt0903747/img" // Breaking Bad
    ContentCategory.ANIME -> "https://images.metahub.space/background/medium/tt2560140/img" // Attack on Titan
    ContentCategory.DOCUMENTARY -> "https://images.metahub.space/background/medium/tt5491994/img" // Planet Earth II
    ContentCategory.LIVE_SPORTS -> "https://images.metahub.space/background/medium/tt8289930/img" // F1 Drive to Survive
    ContentCategory.ANIMATION -> "https://images.metahub.space/background/medium/tt9362722/img" // Spider-Verse
}
