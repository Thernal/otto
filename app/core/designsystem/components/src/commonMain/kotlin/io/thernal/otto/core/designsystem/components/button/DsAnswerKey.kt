package io.thernal.otto.core.designsystem.components.button

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.spinner.DsSpinner
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A key that answers, one of a pair: 48 dp high on a touch screen, 32 on a desk, its label in one line. While
 * [isBusy] the label stays, unseen, and holds its width, and a spinner turns over it in the same box; a press is
 * not taken then. The label never changes with the state; a key not [isEnabled] keeps its place, drawn disabled.
 */
@Composable
internal fun DsAnswerKey(
    label: String,
    onClick: () -> Unit,
    emphasis: DsButtonEmphasis,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
    isBusy: Boolean = false,
    isEnabled: Boolean = true,
) {
    val typography = DsTheme.typography
    val isTouch = density == DsDensity.Touch
    val height = if (isTouch) {
        DsTheme.frame.key
    } else {
        DsTheme.frame.keyDesk
    }
    val style = if (isTouch) {
        typography.label
    } else {
        typography.caption
    }
    val inset = if (isTouch) {
        DsTheme.space.space20
    } else {
        DsTheme.space.space12
    }
    val labelAlpha = if (isBusy) {
        0f
    } else {
        1f
    }

    DsKey(
        onClick = {
            if (!isBusy) {
                onClick()
            }
        },
        emphasis = emphasis,
        shape = RoundedCornerShape(OtTheme.metrics.radiusSm),
        enabled = isEnabled,
        modifier = modifier.height(height),
    ) {
        DsText(
            text = label,
            modifier = Modifier
                .padding(horizontal = inset)
                .alpha(labelAlpha),
            style = style.copy(fontWeight = typography.weights.medium),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isBusy) {
            DsSpinner(color = emphasis.content)
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
    ) {
        DsAnswerKey(label = "Deny", onClick = {}, emphasis = DsButtonEmphasis.secondary, modifier = Modifier.weight(1f))
        DsAnswerKey(
            label = "Allow",
            onClick = {},
            emphasis = DsButtonEmphasis.primary,
            modifier = Modifier.weight(1f),
            isBusy = true,
        )
    }
}
