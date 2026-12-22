package io.thernal.otto.core.designsystem.components.quote

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.quote.preview.DsQuotePreview
import io.thernal.otto.core.designsystem.components.quote.preview.DsQuotePreviewProvider
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.color.DsHue
import io.thernal.otto.core.designsystem.foundation.color.hue
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A quoted message: a 3 dp edge bar down its start in the [hue] of the message's task (the accent without one), the
 * [caption] — who and, when it has one, which task — over the quoted [text] in the secondary ink, cut at [maxLines].
 * [isInBubble] sets it on a tonal overlay with the small radius, for a bubble's top; without it, it is the chip above
 * the composer. [onClick], when given, makes it a key read as [onClickLabel]; [onClose], when given, ends it with a
 * close key named [closeLabel].
 */
@Composable
fun DsQuote(
    caption: String,
    text: String,
    modifier: Modifier = Modifier,
    hue: DsHue? = null,
    maxLines: Int = 1,
    isInBubble: Boolean = false,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    onClose: (() -> Unit)? = null,
    closeLabel: String? = null,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val edge = hue?.accent ?: MaterialTheme.colorScheme.primary
    val interactionSource = remember { MutableInteractionSource() }
    val shape = DsTheme.rounding.radiusXs
    // In a bubble an overlay on its tone; above the composer the chip's own panel (`ck-quote`, design).
    val fill = if (isInBubble) {
        colors.overlay02
    } else {
        colors.background02
    }
    val container = Modifier.clip(shape).background(color = fill)
    val press = if (onClick == null) {
        Modifier
    } else {
        Modifier.pressable(onPress = onClick, interactionSource = interactionSource, label = onClickLabel)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .then(container)
            .then(press),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(DsTheme.borderWidth.edge)
                .fillMaxHeight()
                .background(color = edge),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = space.space8, vertical = space.space4),
            verticalArrangement = Arrangement.spacedBy(space.space2),
        ) {
            DsText(
                text = caption,
                style = typography.caption.copy(fontWeight = typography.weights.bold),
                color = colors.content01,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DsText(
                text = text,
                style = typography.caption,
                color = colors.content02,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onClose != null && closeLabel != null) {
            DsIconButton(
                icon = Lucide.X,
                contentDescription = closeLabel,
                onClick = onClose,
                emphasis = DsButtonEmphasis.quiet,
                density = DsDensity.Desk,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsQuotePreviewProvider::class) sample: DsQuotePreview) {
    DsQuote(
        caption = sample.caption,
        text = sample.text,
        hue = sample.huePlace?.let { place -> DsTheme.colors.hue(place = place) },
        maxLines = sample.maxLines,
        isInBubble = sample.isInBubble,
        onClose = if (sample.isInBubble) {
            null
        } else {
            {}
        },
        closeLabel = "Cancel the reply",
    )
}
