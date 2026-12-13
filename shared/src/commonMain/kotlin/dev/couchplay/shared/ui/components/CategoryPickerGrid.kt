package dev.couchplay.shared.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.CouchColors

/**
 * Visual 6-card Content Categories Picker shared by Onboarding and Settings > General (SPEC §3 & §12.1).
 * Displays flagship backdrop artwork per category so users click/select cards to toggle them on/off.
 */
@Composable
fun CategoryThumbnailPicker(
    enabledCategories: Set<ContentCategory>,
    flagshipArtwork: Map<ContentCategory, String> = emptyMap(),
    onToggleCategory: (ContentCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val rows = ContentCategory.entries.chunked(3)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        rows.forEach { rowCats ->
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
            }
        }
    }
}

@Composable
private fun CategoryVisualCard(
    category: ContentCategory,
    label: String,
    artworkUrl: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (bgStart, bgEnd, icon) = categoryVisualStyle(category)
    FocusableSurface(
        onClick = onClick,
        modifier = modifier.aspectRatio(16f / 9f),
        shape = RoundedCornerShape(14.dp),
        containerColor = bgEnd,
        focusedContainerColor = bgStart,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) Color.White else Color(0x22FFFFFF),
        ),
        focusedBorder = BorderStroke(2.dp, CouchColors.AccentStarlight),
        scaleOnFocus = 1.03f,
        recomposeContentOnFocus = false,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(bgStart, bgEnd))),
            )
            if (!artworkUrl.isNullOrBlank()) {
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
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(if (selected) 0x30090A0E else 0x88090A0E),
                            0.65f to Color(if (selected) 0x7A090A0E else 0xBA090A0E),
                            1.0f to Color(0xEB090A0E),
                        ),
                    ),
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
