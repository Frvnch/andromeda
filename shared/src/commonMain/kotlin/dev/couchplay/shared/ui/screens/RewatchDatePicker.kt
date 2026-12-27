package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.ui.components.AndromedaTooltip
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import dev.seyfarth.tablericons.TablerIcons
import dev.seyfarth.tablericons.outlined.ChevronRight
import dev.seyfarth.tablericons.outlined.RotateClockwise
import kotlinx.datetime.LocalDate

private enum class RewatchStep { DATE_CHOICE, CALENDAR }

internal fun rewatchPopupPosition(
    anchor: IntRect, window: IntSize, popup: IntSize, direction: LayoutDirection, gap: Int,
): IntOffset {
    val minX = gap
    val maxX = (window.width - popup.width - gap).coerceAtLeast(minX)
    val left = anchor.left - popup.width - gap
    val right = anchor.right + gap
    val x = when {
        direction == LayoutDirection.Ltr && right <= maxX -> right
        direction == LayoutDirection.Rtl && left >= minX -> left
        left >= minX -> left
        right <= maxX -> right
        anchor.left > window.width - anchor.right -> left.coerceIn(minX, maxX)
        else -> right.coerceIn(minX, maxX)
    }
    val maxY = (window.height - popup.height - gap).coerceAtLeast(gap)
    val y = (anchor.top + (anchor.height - popup.height) / 2).coerceIn(gap, maxY)
    return IntOffset(x, y)
}

@Composable
internal fun RewatchCounter(count: Int?, todayIso: String, onAdd: (Long) -> Unit) {
    val french = LocalAppStrings.current.isFrench
    val label = if (french) "+1 revisionnage" else "+1 Rewatch"
    val accent = LocalAndromedaAccent.current
    val trigger = remember { FocusRequester() }
    val initialFocus = remember { FocusRequester() }
    val isTv = LocalIsTvDevice.current
    val density = LocalDensity.current
    val viewportHeight = LocalWindowInfo.current.containerSize.height
    val gap = with(density) { 7.dp.roundToPx() }
    var step by remember { mutableStateOf<RewatchStep?>(null) }
    var restoreFocus by remember { mutableStateOf(false) }

    fun close() { step = null; restoreFocus = true }

    LaunchedEffect(restoreFocus) {
        if (restoreFocus) {
            withFrameNanos { }
            runCatching { trigger.requestFocus() }
            restoreFocus = false
        }
    }

    Box {
        AndromedaTooltip(label = label, enabled = step == null) {
            FocusableSurface(
                onClick = { step = RewatchStep.DATE_CHOICE },
                modifier = Modifier.height(40.dp).focusRequester(trigger),
                shape = RoundedCornerShape(999.dp),
                containerColor = Color(0xCC18181D),
                focusedContainerColor = accent.primary,
                contentAlignment = Alignment.Center,
            ) { focused ->
                val color = if (focused) accent.onPrimary else Color.White
                Row(
                    Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(TablerIcons.Outlined.RotateClockwise, label, tint = color, modifier = Modifier.size(16.dp))
                    Text(count?.let { "×$it" } ?: "×—", color = color, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        val active = step
        if (active != null) {
            val position = remember(gap) {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize,
                    ): IntOffset = rewatchPopupPosition(anchorBounds, windowSize, popupContentSize, layoutDirection, gap)
                }
            }
            Popup(popupPositionProvider = position, onDismissRequest = { close() }, properties = PopupProperties(focusable = true)) {
                CompositionLocalProvider(LocalDensity provides if (isTv) density else LocalDensity.current) {
                    TvModalFocusEffect(initialFocus, key = active)
                    val shape = RoundedCornerShape(12.dp)
                    val maxHeight = with(density) { (viewportHeight - 2 * gap).toDp().coerceAtLeast(80.dp) }
                    Column(
                        Modifier.width(if (active == RewatchStep.CALENDAR) 280.dp else 146.dp)
                            .heightIn(max = maxHeight)
                            .clip(shape).background(Color(0xFF15171B)).border(1.dp, Color(0xFF30343C), shape)
                            .verticalScroll(rememberScrollState()).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (active == RewatchStep.DATE_CHOICE) {
                            Text(if (french) "DATE DU REVISIONNAGE" else "REWATCH DATE",
                                Modifier.padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
                                style = MaterialTheme.typography.labelSmall, color = Color.White)
                            RewatchDateAction(if (french) "Aujourd’hui" else "Today",
                                Modifier.fillMaxWidth().focusRequester(initialFocus)) {
                                close()
                                onAdd(currentTimeMillis())
                            }
                            RewatchDateAction(if (french) "Un autre jour" else "Another Day", Modifier.fillMaxWidth()) {
                                step = RewatchStep.CALENDAR
                            }
                        } else {
                            RewatchCalendar(LocalDate.parse(todayIso), french, initialFocus, onBack = { step = RewatchStep.DATE_CHOICE }) {
                                close()
                                onAdd(it)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RewatchCalendar(
    today: LocalDate, french: Boolean, initialFocus: FocusRequester, onBack: () -> Unit, onSelect: (Long) -> Unit,
) {
    val firstMonth = LocalDate(1900, 1, 1)
    val currentMonth = LocalDate(today.year, today.monthNumber, 1)
    var month by remember(today) { mutableStateOf(currentMonth) }
    var selected by remember(today) { mutableStateOf<LocalDate?>(null) }
    val dayMs = 86_400_000L
    val accent = LocalAndromedaAccent.current
    fun offsetMonth(offset: Int): LocalDate {
        val index = month.year * 12 + month.monthNumber - 1 + offset
        return LocalDate(index / 12, index % 12 + 1, 1)
    }
    val months = if (french) listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")
        else listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    val weekdays = if (french) listOf("LUN", "MAR", "MER", "JEU", "VEN", "SAM", "DIM")
        else listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        CalendarArrow(french, previous = true, year = true, enabled = month.year > firstMonth.year) { month = offsetMonth(-12) }
        CalendarArrow(french, previous = true, year = false, enabled = month > firstMonth) { month = offsetMonth(-1) }
        Text("${months[month.monthNumber - 1]} ${month.year}", Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall, color = Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        CalendarArrow(french, previous = false, year = false, enabled = month < currentMonth) { month = offsetMonth(1) }
        CalendarArrow(french, previous = false, year = true, enabled = month.year < currentMonth.year) {
            month = minOf(offsetMonth(12), currentMonth)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        weekdays.forEach { label ->
            Box(Modifier.weight(1f).height(20.dp).background(Color(0xFF22262D), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
    }
    val first = month.toEpochDays()
    val offset = month.dayOfWeek.ordinal
    val rowCount = ((offsetMonth(1).toEpochDays() - first + offset + 6) / 7)
    val initialDay = if (month == currentMonth) today else month
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(rowCount.toInt()) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(7) { column ->
                    val date = LocalDate.fromEpochDays(first + row * 7 + column - offset)
                    if (date.monthNumber != month.monthNumber) {
                        Box(Modifier.weight(1f).height(27.dp))
                    } else {
                        val picked = selected == date
                        val shape = RoundedCornerShape(8.dp)
                        FocusableSurface(
                            onClick = { selected = date },
                            enabled = date <= today,
                            modifier = Modifier.weight(1f).height(27.dp)
                                .then(if (date == initialDay) Modifier.focusRequester(initialFocus) else Modifier)
                                .border(1.dp, if (picked) accent.primary else Color(0xFF323741), shape),
                            shape = shape,
                            containerColor = if (picked) accent.primary.copy(alpha = 0.27f) else Color(0xFF1F2329),
                            focusedContainerColor = Color(0xFF3A444C),
                            scaleOnFocus = 1f,
                            contentAlignment = Alignment.Center,
                        ) { _ ->
                            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = if (date > today) 0.5f else 1f))
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        RewatchDateAction(if (french) "Retour" else "Back", onClick = onBack)
        RewatchDateAction(if (french) "Enregistrer" else "Save Rewatch", enabled = selected != null) {
            selected?.let { onSelect(if (it == today) currentTimeMillis() else it.toEpochDays() * dayMs + dayMs / 2) }
        }
    }
}

@Composable
private fun CalendarArrow(french: Boolean, previous: Boolean, year: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val description = when {
        french && year -> if (previous) "Année précédente" else "Année suivante"
        french -> if (previous) "Mois précédent" else "Mois suivant"
        year -> if (previous) "Previous year" else "Next year"
        else -> if (previous) "Previous month" else "Next month"
    }
    FocusableSurface(onClick = onClick, enabled = enabled, modifier = Modifier.size(26.dp), shape = RoundedCornerShape(8.dp),
        containerColor = Color(0xFF20242A), focusedContainerColor = Color(0xFF3A444C), contentAlignment = Alignment.Center,
    ) { _ ->
        Row {
            repeat(if (year) 2 else 1) { index ->
                Icon(TablerIcons.Outlined.ChevronRight, if (index == 0) description else null,
                    tint = Color.White.copy(alpha = if (enabled) 1f else 0.5f), modifier = Modifier.size(if (year) 10.dp else 16.dp).rotate(if (previous) 180f else 0f))
            }
        }
    }
}

@Composable
private fun RewatchDateAction(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    FocusableSurface(onClick = onClick, enabled = enabled, modifier = modifier.height(32.dp),
        shape = RoundedCornerShape(10.dp), containerColor = Color(0xFF252930),
        focusedContainerColor = Color(0xFF3A444C), contentAlignment = Alignment.CenterStart,
    ) { _ ->
        Text(label, Modifier.padding(horizontal = 8.dp), color = Color.White.copy(alpha = if (enabled) 1f else 0.5f),
            style = MaterialTheme.typography.labelLarge)
    }
}
