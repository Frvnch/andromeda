package dev.couchplay.shared.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.model.SavedAccentSwatchOverride
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.AndromedaAccentPreset
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.DEFAULT_ACCENT_HEX
import dev.couchplay.shared.ui.theme.colorToHex
import dev.couchplay.shared.ui.theme.colorToHsv
import dev.couchplay.shared.ui.theme.contrastSafeOnAccent
import dev.couchplay.shared.ui.theme.hsvToColor
import dev.couchplay.shared.ui.theme.normalizeAccentHex
import dev.couchplay.shared.ui.theme.parseAccentColor
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class QuickAccentSwatch(
    val hex: String,
    val labelEn: String,
    val labelFr: String,
)

internal data class ResolvedAccentSwatch(
    val slotIndex: Int,
    val hex: String,
    val label: String,
    val isCustomized: Boolean,
)

internal val QUICK_ACCENT_SWATCHES = listOf(
    QuickAccentSwatch("#F59E0B", "Solar Amber", "Ambre solaire"),
    QuickAccentSwatch("#FF2E55", "Crimson", "Cramoisi"),
    QuickAccentSwatch("#8B5CF6", "Electric Violet", "Violet électrique"),
    QuickAccentSwatch("#10B981", "Emerald", "Émeraude"),
    QuickAccentSwatch("#06B6D4", "Cyan Pulse", "Cyan vif"),
    QuickAccentSwatch("#FFFFFF", "Pure White", "Blanc pur"),
    QuickAccentSwatch("#FB7185", "Coral Glow", "Corail"),
    QuickAccentSwatch("#6366F1", "Indigo", "Indigo"),
    QuickAccentSwatch("#84CC16", "Electric Lime", "Citron vif"),
    QuickAccentSwatch("#14B8A6", "Teal", "Sarcelle"),
    QuickAccentSwatch("#EC4899", "Magenta", "Magenta"),
    QuickAccentSwatch("#38BDF8", "Sky Blue", "Bleu ciel"),
)

internal fun resolveQuickAccentSwatches(
    overrides: List<SavedAccentSwatchOverride>,
    isFrench: Boolean,
): List<ResolvedAccentSwatch> {
    val bySlot = overrides.associateBy { it.slotIndex }
    return QUICK_ACCENT_SWATCHES.mapIndexed { idx, base ->
        val ov = bySlot[idx]
        val normHex = ov?.let { normalizeAccentHex(it.hex) }
        if (ov != null && normHex != null) {
            ResolvedAccentSwatch(
                slotIndex = idx,
                hex = normHex,
                label = ov.name.trim().ifBlank { normHex },
                isCustomized = true,
            )
        } else {
            ResolvedAccentSwatch(
                slotIndex = idx,
                hex = base.hex,
                label = if (isFrench) base.labelFr else base.labelEn,
                isCustomized = false,
            )
        }
    }
}

private val WHEEL_SWEEP_COLORS = listOf(
    Color(0xFFFF0000), // 0° Red
    Color(0xFFFFFF00), // 60° Yellow
    Color(0xFF00FF00), // 120° Green
    Color(0xFF00FFFF), // 180° Cyan
    Color(0xFF0000FF), // 240° Blue
    Color(0xFFFF00FF), // 300° Magenta
    Color(0xFFFF0000), // 360° Red
)

/**
 * Interactive HSV Accent Color Wheel picker with:
 * - Direct touch/mouse wheel + brightness slider + hex input on Desktop
 * - Smooth D-pad-navigable Hue / Saturation / Brightness steppers on Android TV
 * - Live contrast-safe preview pill (`#000000` vs `#FFFFFF` via WCAG relative luminance)
 * - 12 curated quick swatches + Reset to Default button
 * Zero blur / TV-safe GPU-light rendering.
 */
@Composable
fun AccentColorWheelPicker(
    selectedHex: String,
    onSelectHex: (String) -> Unit,
    customSwatches: List<SavedAccentSwatchOverride> = emptyList(),
    onSaveCustomSwatch: (slotIndex: Int, name: String, hex: String) -> Unit = { _, _, _ -> },
    onRevertCustomSwatch: (slotIndex: Int) -> Unit = {},
    onRevertAllCustomSwatches: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current

    val resolvedSwatches = remember(customSwatches, strings.isFrench) {
        resolveQuickAccentSwatches(customSwatches, strings.isFrench)
    }

    val normalizedSelected = remember(selectedHex) {
        normalizeAccentHex(selectedHex) ?: DEFAULT_ACCENT_HEX
    }
    val initialColor = remember(normalizedSelected) {
        parseAccentColor(normalizedSelected) ?: AndromedaAccentPreset.AMBER.color
    }
    val initialHsv = remember(initialColor) { colorToHsv(initialColor) }

    var hue by remember { mutableFloatStateOf(initialHsv.first) }
    var saturation by remember { mutableFloatStateOf(initialHsv.second) }
    var brightness by remember { mutableFloatStateOf(initialHsv.third) }
    var hexInput by remember { mutableStateOf(normalizedSelected) }
    var hexError by remember { mutableStateOf(false) }

    var showSaveEditor by remember { mutableStateOf(false) }
    var swatchNameInput by remember { mutableStateOf("") }
    var chosenReplaceSlot by remember { mutableStateOf(QUICK_ACCENT_SWATCHES.lastIndex) }

    // Keep wheel & text synced when user picks a swatch or resets externally
    LaunchedEffect(normalizedSelected) {
        val currentComputed = colorToHex(hsvToColor(hue, saturation, brightness))
        if (!currentComputed.equals(normalizedSelected, ignoreCase = true)) {
            val c = parseAccentColor(normalizedSelected) ?: return@LaunchedEffect
            val (h, s, v) = colorToHsv(c)
            hue = h
            saturation = s
            brightness = v
        }
        hexInput = normalizedSelected
        hexError = false
    }

    val currentColor = remember(hue, saturation, brightness) {
        hsvToColor(hue, saturation, brightness)
    }
    val currentHex = remember(currentColor) { colorToHex(currentColor).uppercase() }
    val currentOnColor = remember(currentColor) { contrastSafeOnAccent(currentColor) }
    val isDefault = normalizedSelected.equals(DEFAULT_ACCENT_HEX, ignoreCase = true)

    fun commitHsv(nextH: Float, nextS: Float, nextV: Float) {
        val wrappedH = ((nextH % 360f) + 360f) % 360f
        val clampedS = nextS.coerceIn(0f, 1f)
        val clampedV = nextV.coerceIn(0.15f, 1f)
        hue = wrappedH
        saturation = clampedS
        brightness = clampedV
        val hex = colorToHex(hsvToColor(wrappedH, clampedS, clampedV)).uppercase()
        hexInput = hex
        hexError = false
        onSelectHex(hex)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CouchColors.SurfaceDark)
            .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(14.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header + Reset to Default
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = strings.appearanceAccentTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
                Text(
                    text = strings.appearanceAccentDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CouchColors.TextSecondary,
                )
            }
            if (!isDefault) {
                TvActionButton(
                    label = strings.appearanceResetDefaultBtn,
                    leadingIcon = Icons.Rounded.RestartAlt,
                    compact = true,
                    onClick = { onSelectHex(DEFAULT_ACCENT_HEX) },
                )
            }
        }

        // Inline Save & Replace Quick Swatch Editor
        if (showSaveEditor) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CouchColors.BgDeep)
                    .border(1.dp, currentColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(currentColor)
                            .border(1.dp, Color(0x55FFFFFF), CircleShape),
                    )
                    Text(
                        text = currentHex,
                        color = CouchColors.TextSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CouchColors.SurfaceDark)
                            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        if (swatchNameInput.isEmpty()) {
                            Text(
                                text = strings.appearanceSwatchNamePlaceholder,
                                color = CouchColors.TextMuted,
                                fontSize = 12.5.sp,
                            )
                        }
                        BasicTextField(
                            value = swatchNameInput,
                            onValueChange = { swatchNameInput = it.take(22) },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(currentColor),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TvActionButton(
                        label = strings.appearanceSaveSwatchBtn,
                        primary = true,
                        compact = true,
                        onClick = {
                            onSaveCustomSwatch(chosenReplaceSlot, swatchNameInput, currentHex)
                            showSaveEditor = false
                        },
                    )
                    TvActionButton(
                        label = strings.cancelBtn,
                        compact = true,
                        onClick = { showSaveEditor = false },
                    )
                }

                Text(
                    text = strings.appearanceReplaceSwatchLabel,
                    color = CouchColors.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                resolvedSwatches.chunked(if (isTv) 4 else 6).forEach { rowSlots ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowSlots.forEach { slot ->
                            val slotColor = remember(slot.hex) {
                                parseAccentColor(slot.hex) ?: AndromedaAccentPreset.AMBER.color
                            }
                            val picked = chosenReplaceSlot == slot.slotIndex
                            FocusableSurface(
                                onClick = { chosenReplaceSlot = slot.slotIndex },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                containerColor = if (picked) currentColor.copy(alpha = 0.22f) else CouchColors.SurfaceDark,
                                focusedContainerColor = CouchColors.SurfaceElevated,
                                scaleOnFocus = 1.02f,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (picked) {
                                                Modifier.border(1.dp, currentColor, RoundedCornerShape(8.dp))
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .padding(horizontal = 7.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(slotColor)
                                            .border(0.75.dp, Color(0x45FFFFFF), CircleShape),
                                    )
                                    Text(
                                        text = slot.label,
                                        color = Color.White,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        repeat((if (isTv) 4 else 6) - rowSlots.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Main Wheel + Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // Interactive HSV Color Wheel
            val wheelSize = if (isTv) 164.dp else 176.dp
            Box(
                modifier = Modifier
                    .size(wheelSize)
                    .then(
                        if (isTv) {
                            Modifier
                        } else {
                            Modifier
                                .pointerInput(brightness) {
                                    fun pickAt(pos: Offset) {
                                        val cx = size.width / 2f
                                        val cy = size.height / 2f
                                        val radius = min(cx, cy).coerceAtLeast(1f)
                                        val dx = pos.x - cx
                                        val dy = pos.y - cy
                                        val dist = hypot(dx, dy)
                                        val sat = (dist / radius).coerceIn(0f, 1f)
                                        val deg = ((atan2(dy, dx) * 180.0 / PI).toFloat() + 360f) % 360f
                                        commitHsv(deg, sat, brightness)
                                    }
                                    detectTapGestures { pickAt(it) }
                                }
                                .pointerInput(brightness) {
                                    fun pickAt(pos: Offset) {
                                        val cx = size.width / 2f
                                        val cy = size.height / 2f
                                        val radius = min(cx, cy).coerceAtLeast(1f)
                                        val dx = pos.x - cx
                                        val dy = pos.y - cy
                                        val dist = hypot(dx, dy)
                                        val sat = (dist / radius).coerceIn(0f, 1f)
                                        val deg = ((atan2(dy, dx) * 180.0 / PI).toFloat() + 360f) % 360f
                                        commitHsv(deg, sat, brightness)
                                    }
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        pickAt(change.position)
                                    }
                                }
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.size(wheelSize)) {
                    val radius = min(size.width, size.height) / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Base hue sweep disc
                    drawCircle(
                        brush = Brush.sweepGradient(WHEEL_SWEEP_COLORS, center = center),
                        radius = radius,
                        center = center,
                    )
                    // Radial white center fade (saturation 0 at center -> 1 at edge)
                    drawCircle(
                        brush = Brush.radialGradient(
                            0f to Color.White,
                            1f to Color.Transparent,
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )
                    // Brightness dimming scrim
                    if (brightness < 0.999f) {
                        drawCircle(
                            color = Color.Black.copy(alpha = (1f - brightness).coerceIn(0f, 0.85f)),
                            radius = radius,
                            center = center,
                        )
                    }
                    // Outer crisp ring
                    drawCircle(
                        color = Color(0x38FFFFFF),
                        radius = radius - 1f,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )

                    // Thumb indicator at (hue, saturation)
                    val angleRad = hue * PI / 180.0
                    val thumbDist = saturation * (radius - 6.dp.toPx())
                    val thumbPos = Offset(
                        x = center.x + (cos(angleRad) * thumbDist).toFloat(),
                        y = center.y + (sin(angleRad) * thumbDist).toFloat(),
                    )
                    drawCircle(
                        color = currentColor,
                        radius = 9.dp.toPx(),
                        center = thumbPos,
                    )
                    drawCircle(
                        color = currentOnColor,
                        radius = 9.dp.toPx(),
                        center = thumbPos,
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
            }

            // Right side: Live preview + sliders / TV D-pad steppers + Hex field
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Live Preview Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CouchColors.BgDeep)
                        .border(1.dp, currentColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(currentColor)
                            .border(1.5.dp, Color(0x55FFFFFF), CircleShape),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.appearanceCustomColorLabel,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = currentHex,
                            color = CouchColors.TextSecondary,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    // Contrast-safe interactive Save Swatch pill replacing the static Preview pill
                    FocusableSurface(
                        onClick = {
                            if (!showSaveEditor) {
                                val matchingSlot = resolvedSwatches.firstOrNull {
                                    it.hex.equals(currentHex, ignoreCase = true)
                                }?.slotIndex ?: QUICK_ACCENT_SWATCHES.lastIndex
                                chosenReplaceSlot = matchingSlot
                                swatchNameInput = resolvedSwatches.getOrNull(matchingSlot)
                                    ?.takeIf { it.isCustomized }?.label.orEmpty()
                            }
                            showSaveEditor = !showSaveEditor
                        },
                        shape = RoundedCornerShape(999.dp),
                        containerColor = currentColor,
                        focusedContainerColor = currentColor,
                        scaleOnFocus = 1.04f,
                        contentAlignment = Alignment.Center,
                    ) { _ ->
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                tint = currentOnColor,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = strings.appearanceSaveSwatchBtn,
                                color = currentOnColor,
                                style = LocalTextStyle.current.copy(
                                    fontSize = 12.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeightStyle = LineHeightStyle(
                                        alignment = LineHeightStyle.Alignment.Center,
                                        trim = LineHeightStyle.Trim.Both,
                                    ),
                                ),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (isTv) {
                    // Android TV D-pad navigable HSV steppers
                    TvColorStepperRow(
                        label = strings.appearanceHueLabel,
                        valueText = "${hue.roundToInt()}°",
                        onDecrement = { commitHsv(hue - 15f, saturation, brightness) },
                        onIncrement = { commitHsv(hue + 15f, saturation, brightness) },
                    )
                    TvColorStepperRow(
                        label = strings.appearanceSaturationLabel,
                        valueText = "${(saturation * 100f).roundToInt()}%",
                        onDecrement = { commitHsv(hue, saturation - 0.10f, brightness) },
                        onIncrement = { commitHsv(hue, saturation + 0.10f, brightness) },
                    )
                    TvColorStepperRow(
                        label = strings.appearanceBrightnessLabel,
                        valueText = "${(brightness * 100f).roundToInt()}%",
                        onDecrement = { commitHsv(hue, saturation, brightness - 0.10f) },
                        onIncrement = { commitHsv(hue, saturation, brightness + 0.10f) },
                    )
                } else {
                    // Desktop continuous Brightness & Saturation sliders
                    val brightEndColor = remember(hue, saturation) { hsvToColor(hue, saturation, 1f) }
                    DesktopGradientSlider(
                        label = strings.appearanceBrightnessLabel,
                        valueText = "${(brightness * 100f).roundToInt()}%",
                        fraction = ((brightness - 0.15f) / 0.85f).coerceIn(0f, 1f),
                        startColor = Color(0xFF262626),
                        endColor = brightEndColor,
                        thumbColor = currentColor,
                        thumbBorderColor = currentOnColor,
                        onFractionChange = { f -> commitHsv(hue, saturation, 0.15f + f * 0.85f) },
                    )

                    val satStartColor = remember(brightness) { hsvToColor(hue, 0f, brightness) }
                    val satEndColor = remember(hue, brightness) { hsvToColor(hue, 1f, brightness) }
                    DesktopGradientSlider(
                        label = strings.appearanceSaturationLabel,
                        valueText = "${(saturation * 100f).roundToInt()}%",
                        fraction = saturation,
                        startColor = satStartColor,
                        endColor = satEndColor,
                        thumbColor = currentColor,
                        thumbBorderColor = currentOnColor,
                        onFractionChange = { f -> commitHsv(hue, f, brightness) },
                    )

                    // Direct Hex input on Desktop
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = strings.appearanceHexLabel,
                            color = CouchColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Box(
                            modifier = Modifier
                                .width(126.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CouchColors.BgDeep)
                                .border(
                                    1.dp,
                                    if (hexError) CouchColors.DangerCoral else Color(0x28FFFFFF),
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            BasicTextField(
                                value = hexInput,
                                onValueChange = { raw ->
                                    val filtered = raw.uppercase().take(7)
                                    hexInput = filtered
                                    val normalized = normalizeAccentHex(filtered)
                                    if (normalized != null && filtered.removePrefix("#").length in listOf(3, 6)) {
                                        hexError = false
                                        val c = parseAccentColor(normalized)
                                        if (c != null) {
                                            val (h, s, v) = colorToHsv(c)
                                            hue = h
                                            saturation = s
                                            brightness = v
                                        }
                                        onSelectHex(normalized)
                                    } else {
                                        hexError = filtered.removePrefix("#").length >= 6
                                    }
                                },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(currentColor),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        // Curated Quick Swatches Grid (supports user-saved named slot overrides + revert)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val selectedCustomSwatch = resolvedSwatches.firstOrNull {
                it.isCustomized && it.hex.equals(normalizedSelected, ignoreCase = true)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = strings.appearanceQuickSwatchesLabel,
                    color = CouchColors.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.weight(1f),
                )
                if (selectedCustomSwatch != null) {
                    TvActionButton(
                        label = "${strings.appearanceRevertSwatchBtn} ${selectedCustomSwatch.label}",
                        leadingIcon = Icons.Rounded.RestartAlt,
                        compact = true,
                        onClick = { onRevertCustomSwatch(selectedCustomSwatch.slotIndex) },
                    )
                }
                if (customSwatches.isNotEmpty()) {
                    TvActionButton(
                        label = strings.appearanceRevertAllSwatchesBtn,
                        compact = true,
                        onClick = onRevertAllCustomSwatches,
                    )
                }
            }
            resolvedSwatches.chunked(if (isTv) 4 else 6).forEach { rowSwatches ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowSwatches.forEach { swatch ->
                        val swatchColor = remember(swatch.hex) {
                            parseAccentColor(swatch.hex) ?: AndromedaAccentPreset.AMBER.color
                        }
                        val swatchOn = remember(swatchColor) { contrastSafeOnAccent(swatchColor) }
                        val isSelected = normalizedSelected.equals(swatch.hex, ignoreCase = true)
                        FocusableSurface(
                            onClick = { onSelectHex(swatch.hex) },
                            onLongClick = if (swatch.isCustomized) {
                                { onRevertCustomSwatch(swatch.slotIndex) }
                            } else {
                                null
                            },
                            onSecondaryClick = if (swatch.isCustomized) {
                                { onRevertCustomSwatch(swatch.slotIndex) }
                            } else {
                                null
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            containerColor = if (isSelected) swatchColor.copy(alpha = 0.20f) else CouchColors.BgDeep,
                            focusedContainerColor = CouchColors.SurfaceElevated,
                            scaleOnFocus = 1.03f,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(1.dp, Color(0x45FFFFFF), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = swatchOn,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = swatch.label,
                                    color = Color.White,
                                    style = LocalTextStyle.current.copy(
                                        fontSize = 11.5.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        lineHeightStyle = LineHeightStyle(
                                            alignment = LineHeightStyle.Alignment.Center,
                                            trim = LineHeightStyle.Trim.Both,
                                        ),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (swatch.isCustomized && !isTv) {
                                    Icon(
                                        imageVector = Icons.Rounded.RestartAlt,
                                        contentDescription = strings.appearanceRevertSwatchBtn,
                                        tint = CouchColors.TextMuted,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                    repeat((if (isTv) 4 else 6) - rowSwatches.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopGradientSlider(
    label: String,
    valueText: String,
    fraction: Float,
    startColor: Color,
    endColor: Color,
    thumbColor: Color,
    thumbBorderColor: Color,
    onFractionChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = CouchColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = valueText,
                color = Color.White,
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val f = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onFractionChange(f)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val f = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onFractionChange(f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(18.dp)) {
                val trackH = 10.dp.toPx()
                val topY = (size.height - trackH) / 2f
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(startColor, endColor)),
                    topLeft = Offset(0f, topY),
                    size = androidx.compose.ui.geometry.Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                )
                val cx = (fraction.coerceIn(0f, 1f) * size.width)
                val cy = size.height / 2f
                drawCircle(color = thumbColor, radius = 8.dp.toPx(), center = Offset(cx, cy))
                drawCircle(
                    color = thumbBorderColor,
                    radius = 8.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun TvColorStepperRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            color = CouchColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        FocusableSurface(
            onClick = onDecrement,
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
            containerColor = CouchColors.BgDeep,
            focusedContainerColor = CouchColors.SurfaceElevated,
            scaleOnFocus = 1.06f,
        ) {
            Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = "-",
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = valueText,
            color = Color.White,
            fontSize = 12.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(44.dp),
        )
        FocusableSurface(
            onClick = onIncrement,
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
            containerColor = CouchColors.BgDeep,
            focusedContainerColor = CouchColors.SurfaceElevated,
            scaleOnFocus = 1.06f,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "+",
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
