package io.thernal.otto.core.designsystem.components.worker

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.worker.preview.DsWorkerFoldPreviewProvider
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList

/**
 * The last row of the workers zone, 48 dp (40 at [DsDensity.Desk]): the workers that did not fit, counted by what
 * they are doing — a small glyph and a number each, no words — and a chevron at the end. A count past 99 reads
 * "99+". With a [label], a word stands before the chevron ("All"). [contentDescription] says all of it for a screen reader ("1 more working, 1 failed, 3 idle").
 */
@Composable
fun DsWorkerFold(
    groups: ImmutableList<DsWorkerFoldGroup>,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
    label: String? = null,
) {
    val colors = DsTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val height = when (density) {
        DsDensity.Touch -> DsTheme.frame.rowFold
        DsDensity.Desk -> DsTheme.frame.rowFoldDesk
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height.withFontScale())
            .clip(DsTheme.rounding.radiusSm)
            .pressable(onPress = onClick, interactionSource = interactionSource)
            .clearAndSetSemantics { this.contentDescription = contentDescription }
            .padding(horizontal = DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            groups.forEach { group ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space6),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DsStateGlyph(state = group.state, contentDescription = null, size = DsTheme.frame.glyphSmall)
                    DsText(
                        text = countLabel(group.count),
                        style = DsTheme.typography.labelNum,
                        color = colors.content02,
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        if (label != null) {
            DsText(
                text = label,
                style = DsTheme.typography.label,
                color = colors.content02,
                maxLines = 1,
            )
        }
        DsIcon(
            icon = Lucide.ChevronRight,
            contentDescription = null,
            size = DsTheme.size.iconLg,
            tint = colors.content02,
        )
    }
}

private fun countLabel(count: Int): String {
    return if (count > MAX_COUNT) {
        "$MAX_COUNT+"
    } else {
        count.toString()
    }
}

private const val MAX_COUNT = 99

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsWorkerFoldPreviewProvider::class) groups: ImmutableList<DsWorkerFoldGroup>) {
    DsWorkerFold(groups = groups, contentDescription = "More workers", onClick = {})
}
