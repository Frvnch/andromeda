package dev.couchplay.shared.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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

object CouchColors {
    // Apple TV+ / NuvioTV Cinema Obsidian + Refined Liquid Glass Palette
    val BgVoid = Color(0xFF090A0E)
    val SurfaceDark = Color(0xFF13151C)
    val SurfaceElevated = Color(0xFF1B1E28)
    val GlassDark = Color(0xBD12141C)
    val GlassElevated = Color(0xD9191C26)
    val GlassPill = Color(0x22FFFFFF)
    val GlassRimTop = Color(0x30FFFFFF)
    val GlassRimBright = Color(0x30FFFFFF)
    val GlassRimSoft = Color(0x16FFFFFF)

    val FocusWhite = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xA8F5F5F7)
    val TextMuted = Color(0x66F5F5F7)

    // Restrained semantic accents (star ratings & subtle statuses only)
    val AccentStarlight = Color(0xFFF5C518)
    val AccentNebula = Color(0xFF8AB4F8)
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

private val DarkPalette = darkColorScheme(
    primary = CouchColors.FocusWhite,
    onPrimary = CouchColors.BgVoid,
    secondary = CouchColors.AccentNebula,
    onSecondary = CouchColors.BgVoid,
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
fun CouchPlayTheme(content: @Composable () -> Unit) {
    val regularFont = Font(Res.font.inter_regular, FontWeight.Normal)
    val mediumFont = Font(Res.font.inter_medium, FontWeight.Medium)
    val semiBoldFont = Font(Res.font.inter_semibold, FontWeight.SemiBold)
    val boldFont = Font(Res.font.inter_bold, FontWeight.Bold)

    val interFamily = remember(regularFont, mediumFont, semiBoldFont, boldFont) {
        FontFamily(regularFont, mediumFont, semiBoldFont, boldFont)
    }
    val typography = remember(interFamily) { buildTvTypography(interFamily) }

    MaterialTheme(
        colorScheme = DarkPalette,
        typography = typography,
        content = content,
    )
}
