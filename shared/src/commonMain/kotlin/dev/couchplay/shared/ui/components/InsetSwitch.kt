package dev.couchplay.shared.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent

@Composable
internal fun InsetSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = LocalAndromedaAccent.current.primary,
    activeThumb: Color = LocalAndromedaAccent.current.onPrimary,
) {
    val reduced = LocalReduceAnimations.current
    val thumb by animateDpAsState(if (checked) 20.dp else 3.dp, if (reduced) snap() else tween(170), label = "switchThumb")
    FocusableSurface(
        onClick = { onCheckedChange(!checked) },
        modifier = modifier.width(44.dp).height(26.dp).semantics {
            role = Role.Switch
            toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
        },
        shape = RoundedCornerShape(10.dp),
        containerColor = if (checked) activeColor else Color(0xFF37323A),
        focusedContainerColor = if (checked) activeColor else Color(0xFF49434C),
        scaleOnFocus = 1f,
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = thumb).size(21.dp, 19.dp)
                .background(if (checked) activeThumb else Color(0xFFE7E1E8), RoundedCornerShape(7.dp)),
        )
    }
}
