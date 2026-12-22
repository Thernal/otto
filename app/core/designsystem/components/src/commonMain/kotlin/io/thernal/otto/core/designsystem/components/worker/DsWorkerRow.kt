package io.thernal.otto.core.designsystem.components.worker

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Square
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.tag.DsTag
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.rememberChWidth
import io.thernal.otto.core.designsystem.components.worker.preview.DsWorkerRowPreview
import io.thernal.otto.core.designsystem.components.worker.preview.DsWorkerRowPreviewProvider
import io.thernal.otto.core.designsystem.foundation.color.DsHue
import io.thernal.otto.core.designsystem.foundation.color.hue
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A worker as a row of a fixed height (60 dp, 48 at [DsDensity.Desk]): its [state] glyph (spoken as
 * [stateDescription]), then the task's tag and the [title] over the worker's last [line] in mono — amber when it
 * needs you, red when it failed — and at the end the [account] over the [age]. With [wide] the end is spread into
 * columns: the account, the context ring, the age and a stop key whose place is always kept, so nothing moves when
 * it shows. A row with no [onClick] is a plain row: no press, no ripple. [hasDivider] draws the hairline above every row but the first. Only the brought-in text gives way, in
 * one line with an ellipsis.
 */
@Composable
fun DsWorkerRow(
    state: DsState,
    stateDescription: String,
    task: String,
    title: String,
    line: String,
    account: String,
    age: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    hue: DsHue? = null,
    density: DsDensity = DsDensity.Touch,
    wide: DsWorkerWide? = null,
    hasDivider: Boolean = false,
    onClickLabel: String? = null,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val frame = DsTheme.frame
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val height = when (density) {
        DsDensity.Touch -> frame.rowWorker
        DsDensity.Desk -> frame.rowWorkerDesk
    }
    val mono = typography.caption.copy(fontFamily = typography.fonts.mono)
    val monoNum = typography.captionNum.copy(fontFamily = typography.fonts.mono)
    val lineColor = when (state) {
        DsState.Needs -> colors.attention

        DsState.Failed -> colors.danger

        DsState.Finished -> colors.finished

        DsState.Working,
        DsState.Pending,
        DsState.Queued,
        DsState.Idle,
        DsState.Done,
        DsState.Offline,
        DsState.Stopped,
        -> colors.content02
    }
    val divider = colors.border01
    val dividerWidth = DsTheme.borderWidth.hairline
    val accountStyle = if (wide != null) {
        typography.body
    } else {
        mono
    }
    val accountWidth = rememberChWidth(
        style = accountStyle,
        count = if (wide != null) {
            frame.accountCharsWide
        } else {
            frame.accountChars
        },
    )
    val ageWidth = rememberChWidth(style = typography.body, count = frame.ageChars)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height.withFontScale())
            .drawBehind {
                if (hasDivider) {
                    val stroke = dividerWidth.toPx()
                    drawLine(
                        color = divider,
                        start = Offset(x = 0f, y = stroke / 2),
                        end = Offset(x = size.width, y = stroke / 2),
                        strokeWidth = stroke,
                    )
                }
            }
            .clip(DsTheme.rounding.radiusSm)
            .hoverable(interactionSource)
            .then(
                if (onClick != null) {
                    Modifier.pressable(onPress = onClick, interactionSource = interactionSource, label = onClickLabel)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = DsTheme.space.space8),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsStateGlyph(state = state, contentDescription = stateDescription)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(DsTheme.space.space2),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsTag(text = task, hue = hue)
                DsText(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = typography.label.copy(fontWeight = typography.weights.medium),
                    color = colors.content01,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DsText(
                text = line,
                style = mono,
                color = lineColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (wide == null) {
            Column(
                modifier = Modifier.width(accountWidth),
                verticalArrangement = Arrangement.spacedBy(DsTheme.space.space2),
                horizontalAlignment = Alignment.End,
            ) {
                DsText(
                    text = account,
                    style = mono,
                    color = colors.content02,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                DsText(text = age, style = monoNum, color = colors.content02, maxLines = 1)
            }
        } else {
            DsText(
                text = account,
                modifier = Modifier.width(accountWidth),
                style = mono,
                color = colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DsContextRing(fraction = wide.contextFraction, contentDescription = wide.contextDescription)
            DsText(
                text = age,
                modifier = Modifier.width(ageWidth),
                style = monoNum,
                color = colors.content02,
                maxLines = 1,
            )
            Box(modifier = Modifier.size(frame.keyDesk)) {
                val stop = wide.stop
                if (stop != null && (isHovered || isFocused)) {
                    DsIconButton(
                        icon = stop.icon,
                        contentDescription = stop.description,
                        onClick = stop.onClick,
                        emphasis = DsButtonEmphasis.quiet,
                        density = DsDensity.Desk,
                    )
                }
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsWorkerRowPreviewProvider::class) sample: DsWorkerRowPreview) {
    DsWorkerRow(
        state = sample.state,
        stateDescription = sample.state.name,
        task = sample.task,
        hue = sample.huePlace?.let { place -> DsTheme.colors.hue(place) },
        title = sample.title,
        line = sample.line,
        account = sample.account,
        age = sample.age,
        onClick = {},
        density = sample.density,
        wide = sample.contextFraction?.let { fraction ->
            DsWorkerWide(
                contextFraction = fraction,
                contextDescription = "Context",
                stop = DsWorkerStop(icon = Lucide.Square, description = "Stop this worker", onClick = {}),
            )
        },
        hasDivider = true,
    )
}
