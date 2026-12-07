package dev.couchplay.shared.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.ui.theme.CouchColors

/**
 * Tactile spring-animated Code Slots adapted from React Bits (`CodeSlots.jsx`):
 * Supports both live PIN display (e.g. Simkl device pairing code) and interactive OTP/code input.
 */
@Composable
fun CodeSlotsDisplay(
    code: String,
    slotCount: Int = code.trim().length.coerceIn(4, 12),
    verified: Boolean = false,
    slotWidth: Dp = 42.dp,
    slotHeight: Dp = 50.dp,
    modifier: Modifier = Modifier,
) {
    val clean = code.trim().uppercase()
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (verified) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(slotHeight)
                    .width((slotWidth * slotCount) + (6.dp * (slotCount - 1)))
                    .clip(RoundedCornerShape(12.dp))
                    .background(CouchColors.WatchedEmerald),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Verified",
                    tint = CouchColors.BgVoid,
                    modifier = Modifier.size(26.dp),
                )
            }
        } else {
            for (i in 0 until slotCount) {
                val ch = clean.getOrNull(i)?.toString() ?: ""
                if (ch == "-") {
                    Text(
                        text = "-",
                        color = CouchColors.TextSecondary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    CodeSlotCell(
                        char = ch,
                        active = false,
                        filled = ch.isNotEmpty(),
                        width = slotWidth,
                        height = slotHeight,
                    )
                }
            }
        }
    }
}

@Composable
fun CodeSlotsInput(
    value: String,
    onValueChange: (String) -> Unit,
    length: Int = 6,
    slotWidth: Dp = 44.dp,
    slotHeight: Dp = 52.dp,
    modifier: Modifier = Modifier,
) {
    val isTv = LocalIsTvDevice.current
    val clean = value.uppercase().filter { it.isLetterOrDigit() }.take(length)

    if (!isTv) {
        var focused by remember { mutableStateOf(false) }

        Box(modifier = modifier, contentAlignment = Alignment.CenterStart) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (i in 0 until length) {
                    val ch = clean.getOrNull(i)?.toString() ?: ""
                    val isActive = focused && (i == clean.length.coerceAtMost(length - 1))
                    CodeSlotCell(
                        char = ch,
                        active = isActive,
                        filled = ch.isNotEmpty(),
                        width = slotWidth,
                        height = slotHeight,
                    )
                }
            }

            BasicTextField(
                value = clean,
                onValueChange = { raw -> onValueChange(raw.uppercase().filter { it.isLetterOrDigit() }.take(length)) },
                singleLine = true,
                textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
                cursorBrush = SolidColor(Color.Transparent),
                modifier = Modifier
                    .width((slotWidth * length) + (8.dp * (length - 1)))
                    .height(slotHeight)
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        return
    }

    // Android TV Click-to-Edit mode:
    // Focusing the code slots does not open the keyboard until the user clicks OK.
    var isEditing by remember { mutableStateOf(false) }
    var containerFocused by remember { mutableStateOf(false) }
    var hadInputFocus by remember(isEditing) { mutableStateOf(false) }
    var restoreContainerFocus by remember { mutableStateOf(false) }
    val containerFocus = remember { FocusRequester() }
    val inputFocus = remember { FocusRequester() }
    val interactionSource = remember { MutableInteractionSource() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(isEditing) {
        if (isEditing) {
            runCatching { inputFocus.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
            if (restoreContainerFocus) {
                restoreContainerFocus = false
                runCatching { containerFocus.requestFocus() }
            }
        }
    }

    val totalWidth = (slotWidth * length) + (8.dp * (length - 1))

    Box(
        modifier = modifier
            .then(
                if (!isEditing) {
                    Modifier
                        .focusRequester(containerFocus)
                        .onFocusChanged { containerFocused = it.isFocused }
                        .clickable(interactionSource = interactionSource, indication = null) {
                            isEditing = true
                        }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (i in 0 until length) {
                val ch = clean.getOrNull(i)?.toString() ?: ""
                val isActive = (isEditing || containerFocused) && (i == clean.length.coerceAtMost(length - 1))
                CodeSlotCell(
                    char = ch,
                    active = isActive || (containerFocused && !isEditing),
                    filled = ch.isNotEmpty(),
                    width = slotWidth,
                    height = slotHeight,
                )
            }
        }

        if (isEditing) {
            BasicTextField(
                value = clean,
                onValueChange = { raw -> onValueChange(raw.uppercase().filter { it.isLetterOrDigit() }.take(length)) },
                singleLine = true,
                textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
                cursorBrush = SolidColor(Color.Transparent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        restoreContainerFocus = true
                        isEditing = false
                    },
                ),
                modifier = Modifier
                    .width(totalWidth)
                    .height(slotHeight)
                    .focusRequester(inputFocus)
                    .onFocusChanged { state ->
                        if (state.isFocused) {
                            hadInputFocus = true
                        } else if (hadInputFocus) {
                            isEditing = false
                            keyboardController?.hide()
                        }
                    }
                    .onPreviewKeyEvent { ev ->
                        if (ev.key == Key.Back || ev.key == Key.Escape) {
                            if (ev.type == KeyEventType.KeyUp) {
                                restoreContainerFocus = true
                                isEditing = false
                            }
                            true
                        } else {
                            false
                        }
                    },
            )
        }
    }
}

@Composable
private fun CodeSlotCell(
    char: String,
    active: Boolean,
    filled: Boolean,
    width: Dp,
    height: Dp,
) {
    val isTv = LocalIsTvDevice.current
    val reduceAnimations = LocalReduceAnimations.current
    if (isTv || reduceAnimations) {
        val bg = when {
            filled -> Color(0xFF1F2330)
            active -> Color(0xFF181B26)
            else -> Color(0xFF11131B)
        }
        val borderCol = when {
            active -> Color.White
            filled -> Color(0x40FFFFFF)
            else -> Color(0x1CFFFFFF)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(width)
                .height(height)
                .clip(RoundedCornerShape(12.dp))
                .background(bg)
                .border(BorderStroke(if (active) 2.dp else 1.dp, borderCol), RoundedCornerShape(12.dp)),
        ) {
            Text(
                text = char,
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.sp,
            )
        }
        return
    }

    val popScale by animateFloatAsState(
        targetValue = if (filled) 1f else 0.94f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "slotPop",
    )
    val bg by animateColorAsState(
        targetValue = when {
            filled -> Color(0xFF1F2330)
            active -> Color(0xFF181B26)
            else -> Color(0xFF11131B)
        },
        label = "slotBg",
    )
    val borderCol by animateColorAsState(
        targetValue = when {
            active -> Color.White
            filled -> Color(0x40FFFFFF)
            else -> Color(0x1CFFFFFF)
        },
        label = "slotBorder",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(width)
            .height(height)
            .scale(popScale)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(BorderStroke(if (active) 1.75.dp else 1.dp, borderCol), RoundedCornerShape(12.dp)),
    ) {
        Text(
            text = char,
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp,
        )
    }
}
