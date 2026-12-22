package io.thernal.otto.core.designsystem.components.button

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.large
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.spinner.DsSpinner
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.LocalTextStyle
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The button, with the design's corners: a sentence-case label, which wraps at a large text size rather than run off it.
 * While [isBusy] the label stays, unseen, and holds the width, a spinner turns over it in the same box, and a press
 * is not taken — the label never changes with the work.
 */
@Composable
fun DsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: DsButtonEmphasis = DsButtonEmphasis.primary,
    size: DsButtonSize = DsButtonSize.large,
    enabled: Boolean = true,
    isBusy: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val typography = DsTheme.typography
    val textStyle = size.textStyle.copy(
        fontWeight = typography.weights.medium,
        lineHeight = typography.label.lineHeight,
        textAlign = TextAlign.Center,
        textDecoration = if (emphasis.isUnderlined) {
            TextDecoration.Underline
        } else {
            null
        },
    )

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
        enabled = enabled,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minWidth = DsTheme.size.targetMin, minHeight = size.minHeight)
                .padding(size.padding)
                .alpha(labelAlpha),
            horizontalArrangement = Arrangement.spacedBy(
                space = DsTheme.space.space8,
                alignment = Alignment.CenterHorizontally,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(
                LocalTextStyle provides textStyle,
            ) {
                content()
            }
        }
        if (isBusy) {
            DsSpinner(color = emphasis.content)
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12)) {
        DsButton(onClick = {}) {
            DsText(text = "Pair")
        }
        DsButton(onClick = {}, emphasis = DsButtonEmphasis.secondary) {
            DsText(text = "Continue with Google")
        }
        DsButton(onClick = {}, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
            DsText(text = "Open settings")
        }
        DsButton(onClick = {}, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) {
            DsText(text = "Not now")
        }
        DsButton(onClick = {}, enabled = false) {
            DsText(text = "Pairing")
        }
        DsButton(onClick = {}, emphasis = DsButtonEmphasis.secondary, isBusy = true) {
            DsText(text = "Run")
        }
    }
}
