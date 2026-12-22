package io.thernal.otto.core.designsystem.components.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Paperclip
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The clip inside the composer's field: a press opens the attach menu, which the caller anchors to it. While the menu
 * [isOpen] the clip is an ink disc with a close mark, and a press closes it. [description] names what it opens,
 * [closeDescription] what it does while open.
 */
@Composable
fun DsComposerAttach(
    isOpen: Boolean,
    onToggle: () -> Unit,
    description: String,
    closeDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = DsTheme.colors

    Box(
        modifier = modifier
            .size(DsTheme.size.chip)
            .clip(DsTheme.rounding.radiusPill)
            .background(
                if (isOpen) {
                    colors.content01
                } else {
                    Color.Transparent
                },
            )
            .pressable(
                onPress = onToggle,
                interactionSource = remember { MutableInteractionSource() },
                label = if (isOpen) {
                    closeDescription
                } else {
                    description
                },
                role = Role.Button,
                enabled = enabled,
            ),
        contentAlignment = Alignment.Center,
    ) {
        DsIcon(
            icon = if (isOpen) {
                Lucide.X
            } else {
                Lucide.Paperclip
            },
            contentDescription = null,
            size = DsTheme.size.iconMd,
            tint = when {
                isOpen -> colors.background01
                enabled -> colors.content02
                else -> colors.content03
            },
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsComposerAttach(isOpen = false, onToggle = {}, description = "Attach", closeDescription = "Close")
}
