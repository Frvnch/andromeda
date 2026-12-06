package dev.couchplay.shared.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.sources.BrandEntity
import dev.couchplay.shared.resources.Res
import dev.couchplay.shared.resources.brand_net_amc
import dev.couchplay.shared.resources.brand_net_apple_tv
import dev.couchplay.shared.resources.brand_net_disney_plus
import dev.couchplay.shared.resources.brand_net_fx
import dev.couchplay.shared.resources.brand_net_hbo_max
import dev.couchplay.shared.resources.brand_net_hulu
import dev.couchplay.shared.resources.brand_net_netflix
import dev.couchplay.shared.resources.brand_net_paramount_plus
import dev.couchplay.shared.resources.brand_net_peacock
import dev.couchplay.shared.resources.brand_net_prime_video
import dev.couchplay.shared.resources.brand_net_showtime
import dev.couchplay.shared.resources.brand_studio_a24
import dev.couchplay.shared.resources.brand_studio_blumhouse
import dev.couchplay.shared.resources.brand_studio_lionsgate
import dev.couchplay.shared.resources.brand_studio_lucasfilm
import dev.couchplay.shared.resources.brand_studio_marvel
import dev.couchplay.shared.resources.brand_studio_paramount
import dev.couchplay.shared.resources.brand_studio_pixar
import dev.couchplay.shared.resources.brand_studio_sony
import dev.couchplay.shared.resources.brand_studio_universal
import dev.couchplay.shared.resources.brand_studio_warner
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Local bundled Compose Multiplatform brand logo registry (works identically on Mac & Android TV
 * with zero remote URL failures). Each asset is pre-trimmed and color-balanced for dark cards:
 * monochrome dark marks are rendered crisp white, Peacock keeps its 6 rainbow dots with white text,
 * and full-color logos (Netflix, Prime Video, Hulu, Paramount+, Showtime, Marvel, Warner Bros.,
 * Paramount Pictures) keep their authentic brand colors.
 */
object BrandLogoAssets {
    private val BY_BRAND_ID: Map<String, DrawableResource> = mapOf(
        // Streaming Networks
        "net_netflix" to Res.drawable.brand_net_netflix,
        "net_apple_tv" to Res.drawable.brand_net_apple_tv,
        "net_hbo_max" to Res.drawable.brand_net_hbo_max,
        "net_disney_plus" to Res.drawable.brand_net_disney_plus,
        "net_prime_video" to Res.drawable.brand_net_prime_video,
        "net_hulu" to Res.drawable.brand_net_hulu,
        "net_paramount_plus" to Res.drawable.brand_net_paramount_plus,
        "net_peacock" to Res.drawable.brand_net_peacock,
        "net_fx" to Res.drawable.brand_net_fx,
        "net_amc" to Res.drawable.brand_net_amc,
        "net_showtime" to Res.drawable.brand_net_showtime,
        // Film Studios
        "studio_a24" to Res.drawable.brand_studio_a24,
        "studio_marvel" to Res.drawable.brand_studio_marvel,
        "studio_warner" to Res.drawable.brand_studio_warner,
        "studio_universal" to Res.drawable.brand_studio_universal,
        "studio_paramount" to Res.drawable.brand_studio_paramount,
        "studio_sony" to Res.drawable.brand_studio_sony,
        "studio_pixar" to Res.drawable.brand_studio_pixar,
        "studio_lucasfilm" to Res.drawable.brand_studio_lucasfilm,
        "studio_lionsgate" to Res.drawable.brand_studio_lionsgate,
        "studio_blumhouse" to Res.drawable.brand_studio_blumhouse,
    )

    fun drawableFor(brandId: String): DrawableResource? = BY_BRAND_ID[brandId]

    val bundledBrandIds: Set<String> get() = BY_BRAND_ID.keys

    /**
     * Optical weight calibration per bundled brand logo (widthScale, heightScale) measured from
     * each PNG's ink bounding box, aspect ratio, and pixel fill density so thin ultra-wide
     * wordmarks (Pixar, Lionsgate, Sony, Paramount+), solid blocks (Marvel, FX, HBO/Max),
     * and tall/square emblems (Warner Bros., Paramount Pictures, Prime Video) all share
     * uniform visual presence across every row and grid.
     */
    private val OPTICAL_SCALE_BY_BRAND_ID: Map<String, Pair<Float, Float>> = mapOf(
        // Streaming Networks
        "net_netflix" to (0.94f to 0.86f),
        "net_apple_tv" to (0.86f to 0.88f),
        "net_hbo_max" to (0.82f to 0.78f),
        "net_disney_plus" to (0.86f to 0.94f),
        "net_prime_video" to (0.84f to 0.94f),
        "net_hulu" to (0.80f to 0.76f),
        "net_paramount_plus" to (1.00f to 0.92f),
        "net_peacock" to (0.98f to 0.94f),
        "net_fx" to (0.68f to 0.78f),
        "net_amc" to (0.82f to 0.88f),
        "net_showtime" to (0.90f to 0.86f),
        // Film Studios
        "studio_a24" to (0.82f to 0.82f),
        "studio_marvel" to (0.80f to 0.74f),
        "studio_warner" to (0.72f to 1.00f),
        "studio_universal" to (0.90f to 0.96f),
        "studio_paramount" to (0.80f to 1.00f),
        "studio_sony" to (1.00f to 0.88f),
        "studio_pixar" to (1.00f to 0.92f),
        "studio_lucasfilm" to (0.90f to 0.82f),
        "studio_lionsgate" to (1.00f to 0.88f),
        "studio_blumhouse" to (1.00f to 0.92f),
    )

    fun opticalScaleFor(brandId: String): Pair<Float, Float> =
        OPTICAL_SCALE_BY_BRAND_ID[brandId] ?: (0.90f to 0.90f)
}

/**
 * Renders a brand's bundled local logo centered with [ContentScale.Fit] and optical-weight
 * normalization so wide wordmarks, compact icons, and square emblems appear visually uniform.
 * Falls back cleanly to a remote TMDB logo URL or monogram only if a brand has no bundled asset.
 */
@Composable
fun BrandLogoImage(
    brand: BrandEntity,
    remoteLogoUrl: String?,
    maxWidth: Dp,
    maxHeight: Dp,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val localDrawable = remember(brand.id) { BrandLogoAssets.drawableFor(brand.id) }

    if (localDrawable != null) {
        val painter = painterResource(localDrawable)
        val intrinsic = painter.intrinsicSize
        val aspectRatio = if (intrinsic.width > 0f && intrinsic.height > 0f) {
            intrinsic.width / intrinsic.height
        } else {
            2.4f
        }
        val (optW, optH) = remember(brand.id) { BrandLogoAssets.opticalScaleFor(brand.id) }
        val balancedMaxWidth = if (compact) {
            maxWidth * optW.coerceIn(0.75f, 1.0f)
        } else {
            val arFactor = when {
                aspectRatio > 4.2f -> 1.0f
                aspectRatio < 1.5f -> 0.86f
                else -> 0.95f
            }
            maxWidth * (optW * arFactor).coerceIn(0.60f, 1.0f)
        }
        val balancedMaxHeight = if (compact) {
            maxHeight * optH.coerceIn(0.75f, 1.0f)
        } else {
            val arFactor = when {
                aspectRatio < 1.5f -> 1.06f
                aspectRatio > 4.5f -> 0.84f
                else -> 0.96f
            }
            maxHeight * (optH * arFactor).coerceIn(0.68f, 1.06f)
        }

        BoxWithConstraints(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painter,
                contentDescription = brand.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .sizeIn(
                        maxWidth = balancedMaxWidth.coerceAtMost(this.maxWidth),
                        maxHeight = balancedMaxHeight.coerceAtMost(this.maxHeight),
                    ),
            )
        }
        return
    }

    val accent = Color(brand.accentHex)
    var logoFailed by remember(remoteLogoUrl) { mutableStateOf(false) }
    val logoModel = rememberOptimizedImageModel(
        remoteLogoUrl,
        tvWidthPx = if (compact) 240 else 320,
        tvHeightPx = if (compact) 96 else 140,
    )

    if (logoModel != null && !logoFailed) {
        AsyncImage(
            model = logoModel,
            contentDescription = brand.name,
            contentScale = ContentScale.Fit,
            colorFilter = if (brand.tintLogoWhite) {
                ColorFilter.tint(Color.White, BlendMode.SrcIn)
            } else {
                null
            },
            onError = { logoFailed = true },
            modifier = modifier
                .widthIn(max = maxWidth)
                .heightIn(max = maxHeight),
        )
    } else {
        Text(
            text = brand.monogram,
            color = if (brand.tintLogoWhite) Color.White else accent,
            fontSize = if (compact) 16.sp else if (brand.monogram.length <= 3) 28.sp else 22.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.2.sp,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = modifier,
        )
    }
}
