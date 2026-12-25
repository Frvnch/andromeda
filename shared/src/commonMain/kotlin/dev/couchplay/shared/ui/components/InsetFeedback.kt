package dev.couchplay.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent

@Composable
internal fun InsetError(message: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(13.dp)
    val error = CouchColors.DangerCoral
    Row(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
            .background(error.copy(alpha = 0.10f), shape)
            .border(1.dp, error.copy(alpha = 0.32f), shape)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Rounded.ErrorOutline, null, tint = error, modifier = Modifier.size(18.dp))
        Text(message, color = CouchColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
    }
}

internal data class InsetToast(
    val id: Long,
    val message: String,
    val category: String? = null,
    val durationMs: Long = 4_200L,
)

@Composable
internal fun InsetToastStack(items: List<InsetToast>, onDismiss: (Long) -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Column(
        modifier = modifier
            .focusProperties { canFocus = false }
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.End,
    ) {
        items.asReversed().forEach { toast ->
            androidx.compose.runtime.key(toast.id) {
                androidx.compose.runtime.LaunchedEffect(toast.id) {
                    kotlinx.coroutines.delay(toast.durationMs)
                    onDismiss(toast.id)
                }
                val shape = RoundedCornerShape(15.dp)
                androidx.compose.foundation.layout.Column(
                    Modifier
                        .focusProperties { canFocus = false }
                        .widthIn(max = 350.dp)
                        .background(Color(0xF6232026), shape)
                        .border(1.dp, Color(0x30FFFFFF), shape)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    toast.category?.let { Text(it, color = LocalAndromedaAccent.current.primary, style = MaterialTheme.typography.labelMedium) }
                    Text(toast.message, color = CouchColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
