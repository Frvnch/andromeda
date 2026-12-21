package dev.couchplay.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent

internal fun accessCodeSuffix(input: String): String {
    val upper = input.trim().uppercase()
    val compact = upper.filter { it in 'A'..'Z' || it in '0'..'9' }
    val prefixIncluded = upper.startsWith("ANDR-") || upper.startsWith("ANDR ") ||
        (compact.startsWith("ANDR") && compact.length > 8)
    return (if (prefixIncluded) compact.drop(4) else compact).take(8)
}

@Composable
internal fun AccessCodeInput(
    value: String,
    label: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = LocalAndromedaAccent.current
    val cellShape = RoundedCornerShape(9.dp)
    BasicTextField(
        value = value,
        onValueChange = { onValueChange(accessCodeSuffix(it)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
        textStyle = TextStyle(color = Color.Transparent, fontSize = 16.sp),
        cursorBrush = SolidColor(Color.Transparent),
        modifier = modifier.fillMaxWidth()
            .semantics { contentDescription = label }
            .onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
            Box {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text("ANDR", color = CouchColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    repeat(8) { index ->
                        if (index == 0 || index == 4) Text("–", color = CouchColors.TextMuted, fontSize = 11.sp)
                        val active = focused && index == value.length.coerceAtMost(7)
                        Box(
                            modifier = Modifier.weight(1f).height(41.dp)
                                .background(if (active) accent.primary else Color(0xFF252525), cellShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                value.getOrNull(index)?.toString().orEmpty(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 16.sp,
                                color = if (active) accent.onPrimary else CouchColors.TextPrimary,
                            )
                        }
                    }
                }
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterStart) { inner() }
            }
        },
    )
}
