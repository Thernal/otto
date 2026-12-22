package io.thernal.otto.core.designsystem.components.thread

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.tree.DsTreeChevron
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A turn's inner work folded into one quiet line, as Claude's own apps fold it: a chevron, the [summary] ("12 steps")
 * and, while folded, the [latest] of them cut to one line. A press opens or folds it; [toggleLabel] names the press.
 */
@Composable
fun DsThreadFold(
    summary: String,
    isOpen: Boolean,
    onToggle: () -> Unit,
    toggleLabel: String,
    modifier: Modifier = Modifier,
    latest: String? = null,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .clip(DsTheme.rounding.radiusSm)
            .pressable(onPress = onToggle, interactionSource = interactionSource, label = toggleLabel)
            .padding(horizontal = space.space4, vertical = space.space2),
        horizontalArrangement = Arrangement.spacedBy(space.space6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsTreeChevron(isOpen = isOpen)
        DsText(
            text = summary,
            style = typography.caption.copy(fontWeight = typography.weights.medium),
            color = colors.content02,
            maxLines = 1,
        )
        if (!isOpen && !latest.isNullOrBlank()) {
            DsText(
                text = "$SEPARATOR $latest",
                modifier = Modifier.weight(weight = 1f, fill = false),
                style = typography.caption,
                color = colors.content03,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val SEPARATOR = "·"

@DsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsThreadFold(
            summary = "12 steps",
            isOpen = false,
            onToggle = {},
            toggleLabel = "Open the steps",
            latest = "Bash ./gradlew :apps:desktop:test",
        )
        DsThreadFold(summary = "3 steps", isOpen = true, onToggle = {}, toggleLabel = "Fold the steps")
    }
}
