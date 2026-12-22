package io.thernal.otto.core.designsystem.components.archiverow

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.modelmark.DsModelMark
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * One closed chat: its end's glyph, its name with its model and closing time, where it worked, and its result in two
 * lines. The [marks] — a search's words — are marked in the name and the result.
 */
@Composable
fun DsArchiveRow(
    entry: DsArchiveEntry,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    marks: ImmutableList<String> = persistentListOf(),
    density: DsDensity = DsDensity.Touch,
    isCurrent: Boolean = false,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val frame = DsTheme.frame
    val isDesk = density == DsDensity.Desk
    val mark = SpanStyle(background = colors.interactive01, color = colors.content01)
    val fill = if (isCurrent) {
        colors.background03
    } else {
        Color.Transparent
    }
    val bar = if (isCurrent) {
        colors.interactive02
    } else {
        Color.Transparent
    }
    val barWidth = DsTheme.borderWidth.focus

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = DsTheme.size.targetMin)
            .background(fill)
            .drawBehind { drawRect(color = bar, size = Size(width = barWidth.toPx(), height = size.height)) }
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(),
                role = Role.Button,
                onClick = onPress,
            )
            .semantics { selected = isCurrent }
            .padding(
                horizontal = if (isDesk) {
                    space.space16
                } else {
                    space.gutter
                },
                vertical = if (isDesk) {
                    space.space8
                } else {
                    space.space10
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(
            if (isDesk) {
                space.space10
            } else {
                space.space12
            },
        ),
    ) {
        DsStateGlyph(
            state = entry.state,
            contentDescription = entry.stateDescription,
            modifier = Modifier.padding(top = space.space2),
            size = if (isDesk) {
                frame.glyphSmall
            } else {
                frame.glyph
            },
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(space.space2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(space.space6)) {
                DsText(
                    text = markWords(text = entry.name, words = marks, style = mark),
                    modifier = Modifier.weight(1f),
                    style = if (isDesk) {
                        typography.label
                    } else {
                        typography.body
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.model != null) {
                    DsModelMark(letter = entry.model, description = entry.modelDescription)
                }
                DsText(text = entry.time, style = typography.captionNum, color = colors.content02, maxLines = 1)
            }
            DsText(
                text = entry.where,
                style = typography.caption,
                color = colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.result != null) {
                DsText(
                    text = markWords(text = entry.result, words = marks, style = mark),
                    style = if (isDesk) {
                        typography.caption
                    } else {
                        typography.label
                    },
                    color = colors.content02,
                    maxLines = RESULT_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val RESULT_LINES = 2

@DsAccentsPreview
@Composable
private fun Preview() {
    DsArchiveRow(
        entry = DsArchiveEntry(
            name = "Push routes",
            where = "Otto · mac · feat/push-route",
            time = "11:40",
            state = DsState.Done,
            stateDescription = "Done",
            result = "Every push carries a route to the agent's chat; the old deep link keeps working.",
            model = "S",
            modelDescription = "Sonnet",
        ),
        onPress = {},
        marks = persistentListOf("deep link"),
    )
}
