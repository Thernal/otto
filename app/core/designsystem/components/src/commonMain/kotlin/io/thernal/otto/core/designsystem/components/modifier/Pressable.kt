package io.thernal.otto.core.designsystem.components.modifier

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role

/** A tap with Material's ripple and state layer (its hover tint on a pointer); a pointer over it shows the hand. */
fun Modifier.pressable(
    onPress: () -> Unit,
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    role: Role = Role.Button,
    label: String? = null,
): Modifier {
    val cursor = if (enabled) {
        PointerIcon.Hand
    } else {
        PointerIcon.Default
    }
    return pointerHoverIcon(cursor).clickable(
        interactionSource = interactionSource,
        indication = ripple(),
        enabled = enabled,
        onClickLabel = label,
        role = role,
        onClick = onPress,
    )
}
