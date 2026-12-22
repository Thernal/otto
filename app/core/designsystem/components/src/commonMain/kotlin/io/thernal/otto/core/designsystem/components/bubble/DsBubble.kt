package io.thernal.otto.core.designsystem.components.bubble

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import io.thernal.otto.core.designsystem.components.ask.DsAskKey
import io.thernal.otto.core.designsystem.components.bubble.preview.DsBubblePreview
import io.thernal.otto.core.designsystem.components.bubble.preview.DsBubblePreviewProvider
import io.thernal.otto.core.designsystem.components.button.DsAnswerKey
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.edge.DsEdge
import io.thernal.otto.core.designsystem.components.markdown.DsCodeCopy
import io.thernal.otto.core.designsystem.components.markdown.DsMarkdown
import io.thernal.otto.core.designsystem.components.tag.DsTag
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.color.DsHue
import io.thernal.otto.core.designsystem.foundation.color.hue
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * One message of the chat. Otto's ([isOwner] false) sits on a 3 dp square-ended edge in the task's [hue] (none
 * without a task), over a row of the task's tag ([task]) and the clock [time], then the [text], then — when it
 * asks — the [dismiss] and [go] answers as a pair, the first tonal and the second filled (both tonal for a choice,
 * [isChoice]); on a desk ([density]) the pair spans the bubble, the keys of one width. The owner's is tonal,
 * end-aligned, at most 80% wide, with the time under it. The [text] is [isMarkdown] when it needs it, plain
 * otherwise; a markdown code block wears [copy]'s key. [onTask], when given, makes the tag a key that opens the
 * task, read as [onTaskLabel]. The owner's bubble carries the [quote] it answers, if any, at its top.
 */
@Composable
fun DsBubble(
    text: String,
    time: String,
    modifier: Modifier = Modifier,
    isOwner: Boolean = false,
    task: String? = null,
    hue: DsHue? = null,
    isMarkdown: Boolean = false,
    dismiss: DsAskKey? = null,
    go: DsAskKey? = null,
    isChoice: Boolean = false,
    density: DsDensity = DsDensity.Touch,
    onTask: (() -> Unit)? = null,
    onTaskLabel: String? = null,
    copy: DsCodeCopy? = null,
    quote: (@Composable () -> Unit)? = null,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val scheme = MaterialTheme.colorScheme
    val ink = if (isOwner) {
        scheme.onSecondaryContainer
    } else {
        colors.content01
    }
    val body = @Composable {
        if (isMarkdown) {
            DsMarkdown(text = text.trimEnd(), style = typography.body, color = ink, copy = copy, isInBubble = true)
        } else {
            DsText(text = text, style = typography.body, color = ink)
        }
    }

    if (isOwner) {
        BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Column(
                modifier = Modifier
                    .widthIn(max = maxWidth * OWNER_SHARE)
                    .then(
                        if (quote == null) {
                            Modifier
                        } else {
                            Modifier.width(IntrinsicSize.Max)
                        },
                    )
                    .background(color = scheme.secondaryContainer, shape = DsTheme.rounding.radiusMd)
                    .padding(horizontal = space.space12, vertical = space.space8),
                verticalArrangement = Arrangement.spacedBy(space.space4),
            ) {
                quote?.invoke()
                body()
                DsText(
                    text = time,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(OWNER_TIME_ALPHA),
                    style = typography.captionNum.copy(lineHeight = typography.body.lineHeight),
                    color = ink,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
        return
    }
    DsEdge(color = hue?.accent, modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(space.space4)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(space.space8),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (task != null) {
                    DsTag(text = task, hue = hue, onClick = onTask, onClickLabel = onTaskLabel)
                }
                DsText(text = time, style = typography.captionNum, color = colors.content02, maxLines = 1)
            }
            body()
            if (dismiss != null && go != null) {
                val isDesk = density == DsDensity.Desk
                val keyModifier = if (isDesk) {
                    Modifier.weight(1f)
                } else {
                    Modifier
                }
                Row(
                    modifier = Modifier
                        .padding(top = space.space4)
                        .then(
                            if (isDesk) {
                                Modifier.fillMaxWidth()
                            } else {
                                Modifier
                            },
                        ),
                    horizontalArrangement = Arrangement.spacedBy(space.space8),
                ) {
                    DsAnswerKey(
                        label = dismiss.label,
                        modifier = keyModifier,
                        onClick = dismiss.onClick,
                        emphasis = DsButtonEmphasis.secondary,
                        density = density,
                        isBusy = dismiss.isBusy,
                        isEnabled = dismiss.isEnabled,
                    )
                    DsAnswerKey(
                        label = go.label,
                        modifier = keyModifier,
                        onClick = go.onClick,
                        emphasis = if (isChoice) {
                            DsButtonEmphasis.secondary
                        } else {
                            DsButtonEmphasis.primary
                        },
                        density = density,
                        isBusy = go.isBusy,
                        isEnabled = go.isEnabled,
                    )
                }
            }
        }
    }
}

private const val OWNER_SHARE = 0.8f
private const val OWNER_TIME_ALPHA = 0.72f

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsBubblePreviewProvider::class) sample: DsBubblePreview) {
    DsBubble(
        text = sample.text,
        time = sample.time,
        isOwner = sample.isOwner,
        task = sample.task,
        hue = sample.huePlace?.let { place -> DsTheme.colors.hue(place) },
        isMarkdown = sample.isMarkdown,
        dismiss = sample.dismiss?.let { label -> DsAskKey(label = label, onClick = {}) },
        go = sample.go?.let { label -> DsAskKey(label = label, onClick = {}) },
    )
}
