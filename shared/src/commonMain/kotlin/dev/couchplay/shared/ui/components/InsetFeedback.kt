package dev.couchplay.shared.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HighlightOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

enum class AlertToastVariant {
    SUCCESS,
    WARNING,
    INFO,
    ERROR,
}

private fun findTopLevelSeparator(text: String, sep: String): Int {
    var depth = 0
    val limit = text.length - sep.length
    var i = 0
    while (i <= limit) {
        val ch = text[i]
        if (depth == 0 && text.startsWith(sep, startIndex = i)) {
            return i
        }
        when (ch) {
            '(' -> depth++
            ')' -> if (depth > 0) depth--
        }
        i++
    }
    return -1
}

fun splitAlertToastMessage(
    message: String,
    explicitDescription: String? = null,
): Pair<String, String?> {
    val cleanTitle = message.trim()
    if (!explicitDescription.isNullOrBlank()) {
        return cleanTitle to explicitDescription.trim()
    }
    val emDashIdx = findTopLevelSeparator(cleanTitle, " — ")
    if (emDashIdx > 0) {
        val left = cleanTitle.substring(0, emDashIdx).trim()
        val right = cleanTitle.substring(emDashIdx + 3).trim()
        if (left.isNotEmpty() && right.isNotEmpty()) {
            val formattedRight = right.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase() else ch.toString()
            }
            return left to formattedRight
        }
    }
    val dotIdx = findTopLevelSeparator(cleanTitle, " · ")
    if (dotIdx > 0) {
        val left = cleanTitle.substring(0, dotIdx).trim()
        val right = cleanTitle.substring(dotIdx + 3).trim()
        if (left.isNotEmpty() && right.isNotEmpty()) {
            return left to right
        }
    }
    if (cleanTitle.endsWith(')')) {
        val openIdx = cleanTitle.indexOf('(')
        if (openIdx > 0) {
            val inner = cleanTitle.substring(openIdx + 1, cleanTitle.length - 1).trim()
            if (inner.contains(" · ")) {
                val left = cleanTitle.substring(0, openIdx).trim()
                if (left.isNotEmpty() && inner.isNotEmpty()) {
                    return left to inner
                }
            }
        }
    }
    return cleanTitle to null
}

fun inferAlertToastVariant(
    message: String,
    category: String? = null,
): AlertToastVariant {
    val haystack = "${message.trim()} ${category.orEmpty().trim()}".lowercase()
    if (
        haystack.contains("failed") ||
        haystack.contains("échec") ||
        haystack.contains("could not") ||
        haystack.contains("unable") ||
        haystack.contains("error") ||
        haystack.contains("erreur") ||
        haystack.contains("invalid") ||
        haystack.contains("valide") ||
        haystack.contains("paste a") ||
        haystack.contains("collez") ||
        haystack.contains("cannot") ||
        haystack.contains("impossible") ||
        haystack.contains("introuvable") ||
        haystack.contains("missing")
    ) {
        return AlertToastVariant.ERROR
    }
    if (
        haystack.contains("not released") ||
        haystack.contains("hasn't released") ||
        haystack.contains("hasnt released") ||
        haystack.contains("pas encore sorti") ||
        haystack.contains("protection ip") ||
        haystack.contains("ip protection") ||
        haystack.contains("unavailable") ||
        haystack.contains("indisponible") ||
        haystack.contains("connect simkl") ||
        haystack.contains("connectez simkl") ||
        haystack.contains("short clip") ||
        haystack.contains("extrait court") ||
        haystack.contains("failover") ||
        haystack.contains("basculement") ||
        haystack.contains("warning") ||
        haystack.contains("attention") ||
        haystack.contains("offline") ||
        haystack.contains("hors ligne") ||
        haystack.contains("permission")
    ) {
        return AlertToastVariant.WARNING
    }
    if (
        haystack.contains("added") ||
        haystack.contains("ajouté") ||
        haystack.contains("created") ||
        haystack.contains("créé") ||
        haystack.contains("créée") ||
        haystack.contains("saved") ||
        haystack.contains("enregistré") ||
        haystack.contains("enregistrée") ||
        haystack.contains("updated") ||
        haystack.contains("mis à jour") ||
        haystack.contains("mise à jour") ||
        haystack.contains("synced") ||
        haystack.contains("synchronisé") ||
        haystack.contains("approved") ||
        haystack.contains("approuvé") ||
        haystack.contains("enabled") ||
        haystack.contains("activé") ||
        haystack.contains("activées") ||
        haystack.contains("copied") ||
        haystack.contains("copié") ||
        haystack.contains("up to date") ||
        haystack.contains("à jour") ||
        haystack.contains("sent") ||
        haystack.contains("envoyée") ||
        haystack.contains("connected") ||
        haystack.contains("connecté") ||
        haystack.contains("restored") ||
        haystack.contains("restauré")
    ) {
        return AlertToastVariant.SUCCESS
    }
    return AlertToastVariant.INFO
}

@Composable
fun AlertToastCard(
    variant: AlertToastVariant,
    title: String,
    description: String? = null,
    onClose: (() -> Unit)? = null,
    focusableClose: Boolean = false,
    iconOverride: ImageVector? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val isTv = LocalIsTvDevice.current
    val shape = RoundedCornerShape(10.dp)
    val surfaceColor = Color(0xF60F0F13)

    val (borderColor, iconTint, defaultIcon) = when (variant) {
        AlertToastVariant.SUCCESS -> Triple(
            Color(0xFF15803D),
            Color(0xFF22C55E),
            Icons.Rounded.CheckCircleOutline,
        )
        AlertToastVariant.WARNING -> Triple(
            Color(0xFFA16207),
            Color(0xFFEAB308),
            Icons.Rounded.WarningAmber,
        )
        AlertToastVariant.INFO -> Triple(
            Color(0xFF1D4ED8),
            Color(0xFF3B82F6),
            Icons.Outlined.Info,
        )
        AlertToastVariant.ERROR -> Triple(
            Color(0xFFB91C1C),
            Color(0xFFEF4444),
            Icons.Rounded.HighlightOff,
        )
    }

    val hasDescription = !description.isNullOrBlank()
    val baseShadow = if (!isTv) {
        Modifier.shadow(
            elevation = 10.dp,
            shape = shape,
            ambientColor = Color(0x66000000),
            spotColor = Color(0x88000000),
        )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .then(if (focusableClose) Modifier else Modifier.focusProperties { canFocus = false })
            .then(baseShadow)
            .clip(shape)
            .background(surfaceColor, shape)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = if (compact) 9.dp else 16.dp, vertical = if (compact) 5.dp else 13.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 12.dp),
        verticalAlignment = if (hasDescription) Alignment.Top else Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = iconOverride ?: defaultIcon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier
                .padding(top = if (hasDescription) 1.dp else 0.dp)
                .size(if (compact) 14.dp else 22.dp),
        )

        Column(
            modifier = if (compact) Modifier else Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                color = Color(0xFFF5F5F7),
                style = LocalTextStyle.current.copy(
                    fontSize = if (compact) 12.sp else 13.5.sp,
                    lineHeight = if (compact) 15.sp else 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both,
                    ),
                ),
            )
            if (hasDescription) {
                Text(
                    text = description.orEmpty(),
                    color = Color(0xE6D4D4D8),
                    style = LocalTextStyle.current.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.Both,
                        ),
                    ),
                )
            }
        }

        if (trailingAction != null) {
            trailingAction()
        }

        if (onClose != null) {
            if (focusableClose) {
                FocusableSurface(
                    onClick = onClose,
                    modifier = Modifier.size(26.dp),
                    shape = CircleShape,
                    containerColor = Color(0x14FFFFFF),
                    focusedContainerColor = Color.White,
                    contentAlignment = Alignment.Center,
                ) { focused ->
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = if (focused) Color(0xFF09090B) else Color(0xB3F5F5F7),
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else {
                val closeInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .focusProperties { canFocus = false }
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = null,
                            onClick = onClose,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color(0xB3F5F5F7),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun InsetError(message: String, modifier: Modifier = Modifier) {
    val (title, description) = remember(message) { splitAlertToastMessage(message) }
    AlertToastCard(
        variant = AlertToastVariant.ERROR,
        title = title,
        description = description,
        onClose = null,
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

internal data class InsetToast(
    val id: Long,
    val title: String,
    val description: String? = null,
    val variant: AlertToastVariant = AlertToastVariant.INFO,
    val durationMs: Long = 4_200L,
)

@Composable
internal fun InsetToastStack(
    items: List<InsetToast>,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier,
    compactNotice: String? = null,
) {
    val reduceAnimations = LocalReduceAnimations.current
    Column(
        modifier = modifier
            .focusProperties { canFocus = false }
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.End,
    ) {
        items.asReversed().forEach { toast ->
            key(toast.id) {
                var visible by remember { mutableStateOf(reduceAnimations) }
                LaunchedEffect(toast.id) {
                    visible = true
                    delay(toast.durationMs)
                    if (!reduceAnimations) {
                        visible = false
                        delay(150L)
                    }
                    onDismiss(toast.id)
                }
                AnimatedVisibility(
                    visible = visible,
                    enter = if (reduceAnimations) {
                        EnterTransition.None
                    } else {
                        fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.95f)
                    },
                    exit = if (reduceAnimations) {
                        ExitTransition.None
                    } else {
                        fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.95f)
                    },
                ) {
                    AlertToastCard(
                        variant = toast.variant,
                        title = toast.title,
                        description = toast.description,
                        onClose = { onDismiss(toast.id) },
                        modifier = Modifier.widthIn(min = 260.dp, max = 384.dp),
                    )
                }
            }
        }
        compactNotice?.let { notice ->
            AlertToastCard(
                variant = AlertToastVariant.WARNING,
                title = notice,
                compact = true,
            )
        }
    }
}
