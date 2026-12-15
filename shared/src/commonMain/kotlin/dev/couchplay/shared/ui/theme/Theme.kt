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
import org.jetbrains.compose.resources.Font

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
    EMERALD("emerald", "#10B981", Color(0xFF10B981), Color(0xFF04130D), "Emerald", "Émeraude"),
    AMBER("amber", "#F59E0B", Color(0xFFF59E0B), Color(0xFF140D00), "Solar Amber", "Ambre solaire"),
    CYAN("cyan", "#06B6D4", Color(0xFF06B6D4), Color(0xFF021318), "Cyan Pulse", "Cyan vif"),
    WHITE("white", "#FFFFFF", Color(0xFFFFFFFF), Color(0xFF09090B), "Pure White", "Blanc pur");

    companion object {
        fun fromHexOrId(raw: String?): AndromedaAccentPreset {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull {
                it.hex.equals(clean, ignoreCase = true) || it.id.equals(clean, ignoreCase = true)
            } ?: AMBER
        }
    }
}

@Immutable
data class AndromedaAccentPalette(
    val preset: AndromedaAccentPreset,
    val primary: Color = preset.color,
    val onPrimary: Color = preset.onColor,
    val soft: Color = preset.color.copy(alpha = 0.18f),
    val border: Color = preset.color.copy(alpha = 0.45f),
    val glow: Color = preset.color.copy(alpha = 0.28f),
)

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
    val accentPreset = remember(accentHex) { AndromedaAccentPreset.fromHexOrId(accentHex) }
    val accentPalette = remember(accentPreset) { AndromedaAccentPalette(accentPreset) }
    val colorScheme = remember(accentPalette) { buildDarkPalette(accentPalette) }

    CompositionLocalProvider(LocalAndromedaAccent provides accentPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
