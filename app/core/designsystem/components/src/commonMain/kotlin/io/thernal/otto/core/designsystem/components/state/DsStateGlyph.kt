package io.thernal.otto.core.designsystem.components.state

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Circle
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.CircleSlash
import com.composables.icons.lucide.Hand
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.state.preview.DsStateGlyphPreviewProvider
import io.thernal.otto.core.designsystem.foundation.color.working
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * What something is doing, told by its shape and not by a word: a filled disc for [DsState.Needs] (the amber one),
 * [DsState.Failed] (the red one) and [DsState.Finished] (the green one), a turning teal arc for working, and a quiet
 * outline for the rest. The word is never written beside it; [contentDescription] is what a screen reader says,
 * `null` where the glyph repeats a text beside it.
 */
@Composable
fun DsStateGlyph(
    state: DsState,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = DsTheme.frame.glyph,
) {
    val colors = DsTheme.colors

    Box(
        modifier = modifier
            .size(size)
            .clearAndSetSemantics {
                if (contentDescription != null) {
                    role = Role.Image
                    this.contentDescription = contentDescription
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            DsState.Needs -> StateDisc(
                container = colors.attention,
                icon = Lucide.Hand,
                ink = colors.onAttention,
                size = size,
            )

            DsState.Failed -> StateDisc(
                container = colors.danger,
                icon = Lucide.X,
                ink = colors.onDanger,
                size = size,
            )

            DsState.Finished -> StateDisc(
                container = colors.finished,
                icon = Lucide.Check,
                ink = colors.onFinished,
                size = size,
            )

            DsState.Working -> StateSpin(color = colors.working, size = size * DsTheme.frame.glyphIconShare)

            DsState.Pending -> StateOutline(icon = Lucide.Hourglass, tint = colors.working, size = size)

            DsState.Queued -> StateOutline(icon = Lucide.CircleDashed, tint = colors.content02, size = size)

            DsState.Idle -> StateOutline(icon = Lucide.Circle, tint = colors.content03, size = size)

            DsState.Done -> StateOutline(icon = Lucide.Check, tint = colors.content02, size = size)

            DsState.Offline, DsState.Stopped -> StateOutline(
                icon = Lucide.CircleSlash,
                tint = colors.content03,
                size = size,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsStateGlyphPreviewProvider::class) size: Dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space12)) {
        DsState.entries.forEach { state ->
            DsStateGlyph(state = state, contentDescription = state.name, size = size)
        }
    }
}
