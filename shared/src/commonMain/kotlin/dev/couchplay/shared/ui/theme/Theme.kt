package dev.couchplay.shared.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.resources.Res
import dev.couchplay.shared.resources.inter_bold
import dev.couchplay.shared.resources.inter_medium
import dev.couchplay.shared.resources.inter_regular
import dev.couchplay.shared.resources.inter_semibold
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.Font

const val DEFAULT_ACCENT_HEX: String = "#F59E0B"

/**
 * Normalizes a hex string (`#RRGGBB`, `RRGGBB`, `#RGB`) or preset id (`"amber"`, `"crimson"`, ...)
 * into canonical uppercase `#RRGGBB`, or returns `null` if invalid.
 */
fun normalizeAccentHex(raw: String?): String? {
    val clean = raw?.trim().orEmpty()
    if (clean.isEmpty()) return null
    AndromedaAccentPreset.entries.firstOrNull {
        it.id.equals(clean, ignoreCase = true) || it.hex.equals(clean, ignoreCase = true)
    }?.let { return it.hex.uppercase() }

    val hex = clean.removePrefix("#")
    val expanded = when {
        hex.length == 3 && hex.all { it in "0123456789abcdefABCDEF" } ->
            buildString(6) { hex.forEach { append(it); append(it) } }
        hex.length == 6 && hex.all { it in "0123456789abcdefABCDEF" } -> hex
        else -> return null
    }
    return "#${expanded.uppercase()}"
}

fun parseAccentColor(raw: String?): Color? {
    val normalized = normalizeAccentHex(raw) ?: return null
    val rgb = normalized.removePrefix("#").toLongOrNull(16) ?: return null
    return Color((0xFF000000L or rgb).toInt())
}

fun colorToHex(color: Color): String {
    val r = (color.red.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    val g = (color.green.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    val b = (color.blue.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
    return "#" +
        r.toString(16).padStart(2, '0') +
        g.toString(16).padStart(2, '0') +
        b.toString(16).padStart(2, '0')
}

/** Converts HSV (hue `[0, 360)`, saturation `[0, 1]`, value `[0, 1]`) to Compose [Color]. */
fun hsvToColor(hue: Float, saturation: Float, value: Float): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = saturation.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

/** Converts Compose [Color] to HSV `(hue [0, 360), saturation [0, 1], value [0, 1])`. */
fun colorToHsv(color: Color): Triple<Float, Float, Float> {
    val r = color.red.coerceIn(0f, 1f)
    val g = color.green.coerceIn(0f, 1f)
    val b = color.blue.coerceIn(0f, 1f)
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC
    val hue = when {
        delta == 0f -> 0f
        maxC == r -> 60f * (((g - b) / delta) % 6f)
        maxC == g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val sat = if (maxC == 0f) 0f else delta / maxC
    return Triple(hue, sat, maxC)
}

/** WCAG 2.1 relative luminance for an sRGB color in `[0.0, 1.0]`. */
fun wcagRelativeLuminance(color: Color): Double {
    fun linearize(channel: Float): Double {
        val c = channel.coerceIn(0f, 1f).toDouble()
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    val r = linearize(color.red)
    val g = linearize(color.green)
    val b = linearize(color.blue)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

/** Contrast-safe foreground text/icon color (`#000000` on bright accents, `#FFFFFF` on dark accents). */
fun contrastSafeOnAccent(color: Color): Color {
    val lum = wcagRelativeLuminance(color)
    val blackContrast = (lum + 0.05) / 0.05
    val whiteContrast = 1.05 / (lum + 0.05)
    return if (blackContrast >= whiteContrast) Color(0xFF000000) else Color(0xFFFFFFFF)
}

enum class AndromedaAccentPreset(
    val id: String,
    val hex: String,
    val color: Color,
    val onColor: Color,
    val labelEn: String,
    val labelFr: String,
) {
    CRIMSON("crimson", "#FF2E55", Color(0xFFFF2E55), Color.White, "Crimson", "Cramoisi"),
    VIOLET("violet", "#8B5CF6", Color(0xFF8B5CF6), Color.White, "Electric Violet", "Violet électrique"),
    EMERALD("emerald", "#10B981", Color(0xFF10B981), Color(0xFF000000), "Emerald", "Émeraude"),
    AMBER("amber", "#F59E0B", Color(0xFFF59E0B), Color(0xFF000000), "Solar Amber", "Ambre solaire"),
    CYAN("cyan", "#06B6D4", Color(0xFF06B6D4), Color(0xFF000000), "Cyan Pulse", "Cyan vif"),
    WHITE("white", "#FFFFFF", Color(0xFFFFFFFF), Color(0xFF000000), "Pure White", "Blanc pur");

    companion object {
        fun fromHexOrId(raw: String?): AndromedaAccentPreset {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull {
                it.hex.equals(clean, ignoreCase = true) || it.id.equals(clean, ignoreCase = true)
            } ?: AMBER
        }

        fun matchExact(raw: String?): AndromedaAccentPreset? {
            val normalized = normalizeAccentHex(raw) ?: return null
            return entries.firstOrNull { it.hex.equals(normalized, ignoreCase = true) }
        }
    }
}

@Immutable
data class AndromedaAccentPalette(
    val hex: String,
    val preset: AndromedaAccentPreset?,
    val primary: Color,
    val onPrimary: Color = contrastSafeOnAccent(primary),
    val soft: Color = primary.copy(alpha = 0.18f),
    val border: Color = primary.copy(alpha = 0.45f),
    val glow: Color = primary.copy(alpha = 0.28f),
) {
    constructor(preset: AndromedaAccentPreset) : this(
        hex = preset.hex,
        preset = preset,
        primary = preset.color,
        onPrimary = contrastSafeOnAccent(preset.color),
    )

    companion object {
        fun fromHexOrId(raw: String?): AndromedaAccentPalette {
            val normalized = normalizeAccentHex(raw) ?: DEFAULT_ACCENT_HEX
            val matchedPreset = AndromedaAccentPreset.matchExact(normalized)
            val color = matchedPreset?.color ?: parseAccentColor(normalized) ?: AndromedaAccentPreset.AMBER.color
            return AndromedaAccentPalette(
                hex = normalized,
                preset = matchedPreset,
                primary = color,
                onPrimary = contrastSafeOnAccent(color),
            )
        }
    }
}

val LocalAndromedaAccent = staticCompositionLocalOf {
    AndromedaAccentPalette(AndromedaAccentPreset.AMBER)
}

object CouchColors {
    // Pure OLED Black + Neutral Dark Charcoal Palette (zero bluish slate cast)
    val BgVoid = Color(0xFF000000)
    val BgDeep = Color(0xFF09090B)
    val SurfaceDark = Color(0xFF121215)
    val SurfaceElevated = Color(0xFF1C1C21)
    val GlassDark = Color(0xCC09090B)
    val GlassElevated = Color(0xE0121215)
    val GlassPill = Color(0x20FFFFFF)
    val GlassRimTop = Color(0x2AFFFFFF)
    val GlassRimBright = Color(0x32FFFFFF)
    val GlassRimSoft = Color(0x18FFFFFF)

    val FocusWhite = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xA8F5F5F7)
    val TextMuted = Color(0x66F5F5F7)

    // Semantic accents (primary UI accent is driven dynamically by LocalAndromedaAccent)
    val AccentStarlight = Color(0xFFF5C518)
    val AccentNebula = Color(0xFFFF2E55)
    val WatchedEmerald = Color(0xFF30D158)
    val DangerCoral = Color(0xFFFF453A)

    // Compatibility aliases
    val BgObsidian = BgVoid
    val SurfaceGlass = GlassElevated
    val SurfaceBorder = GlassRimSoft
    val AccentAmber = AccentStarlight
    val AccentAmberSoft = Color(0x24F5C518)
    val AccentWhite = FocusWhite
}

private fun buildDarkPalette(accent: AndromedaAccentPalette) = darkColorScheme(
    primary = accent.primary,
    onPrimary = accent.onPrimary,
    secondary = accent.primary,
    onSecondary = accent.onPrimary,
    background = CouchColors.BgVoid,
    onBackground = CouchColors.TextPrimary,
    surface = CouchColors.SurfaceDark,
    onSurface = CouchColors.TextPrimary,
    surfaceVariant = CouchColors.SurfaceElevated,
    onSurfaceVariant = CouchColors.TextSecondary,
    error = CouchColors.DangerCoral,
)

private fun buildTvTypography(inter: FontFamily): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = inter,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.8).sp,
        color = CouchColors.TextPrimary,
    ),
    headlineMedium = TextStyle(
        fontFamily = inter,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
        color = CouchColors.TextPrimary,
    ),
    titleLarge = TextStyle(
        fontFamily = inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        color = CouchColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontFamily = inter,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        color = CouchColors.TextPrimary,
    ),
    bodyLarge = TextStyle(
        fontFamily = inter,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        color = CouchColors.TextSecondary,
    ),
    bodyMedium = TextStyle(
        fontFamily = inter,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        color = CouchColors.TextSecondary,
    ),
    labelLarge = TextStyle(
        fontFamily = inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        color = CouchColors.TextPrimary,
    ),
    labelMedium = TextStyle(
        fontFamily = inter,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
        color = CouchColors.TextSecondary,
    ),
)

@Composable
fun CouchPlayTheme(
    accentHex: String = AndromedaAccentPreset.AMBER.hex,
    content: @Composable () -> Unit,
) {
    val regularFont = Font(Res.font.inter_regular, FontWeight.Normal)
    val mediumFont = Font(Res.font.inter_medium, FontWeight.Medium)
    val semiBoldFont = Font(Res.font.inter_semibold, FontWeight.SemiBold)
    val boldFont = Font(Res.font.inter_bold, FontWeight.Bold)

    val interFamily = remember(regularFont, mediumFont, semiBoldFont, boldFont) {
        FontFamily(regularFont, mediumFont, semiBoldFont, boldFont)
    }
    val typography = remember(interFamily) { buildTvTypography(interFamily) }
    val accentPalette = remember(accentHex) { AndromedaAccentPalette.fromHexOrId(accentHex) }
    val colorScheme = remember(accentPalette) { buildDarkPalette(accentPalette) }

    CompositionLocalProvider(LocalAndromedaAccent provides accentPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
