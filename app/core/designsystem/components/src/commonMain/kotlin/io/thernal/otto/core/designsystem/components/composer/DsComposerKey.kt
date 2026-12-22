package io.thernal.otto.core.designsystem.components.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview

/**
 * A key inside a phone's message field: a finger's target around a glyph, which stands alone at rest (the microphone)
 * and on a disc of the accent when it is what to press now ([isFilled]: send, or stop while it listens).
 */
@Composable
fun DsComposerKey(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFilled: Boolean = false,
    isEnabled: Boolean = true,
    isBusy: Boolean = false,
) {
    val colors = OtTheme.colors
    val ink = when {
        isFilled -> colors.contentOnAccent
        isEnabled -> colors.content02
        else -> colors.content05
    }
    val ground = if (isFilled) {
        colors.interactive01
    } else {
        Color.Transparent
    }

    Box(
        modifier = modifier
            .size(TargetSide)
            .clip(CircleShape)
            .pressable(
                onPress = onClick,
                interactionSource = remember { MutableInteractionSource() },
                label = label,
                role = Role.Button,
                enabled = isEnabled && !isBusy,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(DiscSide)
                .background(color = ground, shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(GlyphSide), color = ink, strokeWidth = 2.dp)
            } else {
                DsIcon(icon = icon, contentDescription = label, size = GlyphSide, tint = ink)
            }
        }
    }
}

private val TargetSide = 48.dp
private val DiscSide = 36.dp
private val GlyphSide = 20.dp

@DsPreview
@Composable
private fun Preview() {
    Box {
        DsComposerKey(icon = Lucide.Mic, label = "Speak", onClick = {})
        DsComposerKey(icon = Lucide.ArrowUp, label = "Send", onClick = {}, isFilled = true)
    }
}
