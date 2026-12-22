package io.thernal.otto.core.designsystem.components.ask

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Smartphone
import io.thernal.otto.core.designsystem.components.ask.preview.DsAskCardPreview
import io.thernal.otto.core.designsystem.components.ask.preview.DsAskCardPreviewProvider
import io.thernal.otto.core.designsystem.components.button.DsAnswerKey
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.tag.DsTag
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.rememberChWidth
import io.thernal.otto.core.designsystem.foundation.color.DsHue
import io.thernal.otto.core.designsystem.foundation.color.hue
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The card of a [DsZone][io.thernal.otto.core.designsystem.components.zone.DsZone]'s Needs-you body, which it
 * fills: a top row (the task's tag, where it was asked, its age — with an hourglass when it is a countdown, so
 * [age] is what is left), the [title] in one line, the [body] — text or, with [isCode], a command in mono, two lines
 * at most and clipped at the box the rest leaves — and two answers as a pair: [dismiss] first, tonal, and [go], filled; for a
 * choice ([isChoice]) both are tonal. The card never grows: only the brought-in text gives way, with an ellipsis or
 * the clip; on a desk card a cut body has "Show all", which opens it to scroll in the same box, and "Show less".
 * [ageDescription] is what a screen reader says for the age ("Asked 16m ago"). A card answered only on
 * the phone has [elsewhere] — "Answer on the phone" — in place of its two keys, in a row of their height; a [failure]
 * ("Not delivered — try again") takes the place of [where], in the danger ink. With [onClick] a tap on the card
 * outside its keys opens where it came from; [onClickLabel] is what a screen reader says it does.
 */
@Composable
fun DsAskCard(
    task: String,
    hue: DsHue?,
    where: String,
    age: String,
    title: String,
    body: String,
    dismiss: DsAskKey,
    go: DsAskKey,
    modifier: Modifier = Modifier,
    isCode: Boolean = false,
    isChoice: Boolean = false,
    isCountdown: Boolean = false,
    ageDescription: String? = null,
    density: DsDensity = DsDensity.Touch,
    elsewhere: String? = null,
    failure: String? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
) {
    val colors = DsTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val shape = DsTheme.rounding.radiusMd
    val typography = DsTheme.typography
    val whereColor = if (failure != null) {
        colors.danger
    } else {
        colors.content02
    }
    val ageWidth = rememberChWidth(style = typography.captionNum, count = DsTheme.frame.ageChars)
    // The command breaks anywhere: a zero-width space between its characters, in what is shown, not in what is kept.
    val breakable = remember(body, isCode) {
        if (isCode) {
            body.toList().joinToString(separator = "\u200B")
        } else {
            body
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(color = colors.background04, shape = shape)
            .then(
                onClick?.let { open ->
                    Modifier.pressable(onPress = open, interactionSource = interactionSource, label = onClickLabel)
                } ?: Modifier,
            )
            .padding(DsTheme.space.space12),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(DsTheme.frame.askTop.withFontScale()),
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsTag(text = task, hue = hue)
            DsText(
                text = failure ?: where,
                modifier = Modifier.weight(1f),
                style = typography.caption,
                color = whereColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.semantics { ageDescription?.let { contentDescription = it } },
                horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isCountdown) {
                    DsIcon(
                        icon = Lucide.Hourglass,
                        contentDescription = null,
                        size = DsTheme.size.iconSm,
                        tint = colors.content02,
                    )
                }
                DsText(
                    text = age,
                    modifier = Modifier.widthIn(min = ageWidth),
                    style = typography.captionNum,
                    color = colors.content02,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
        DsText(
            text = title,
            style = typography.heading,
            color = colors.content01,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val isDesk = density == DsDensity.Desk && elsewhere == null
        var isOpen by remember(body) { mutableStateOf(false) }
        var isCut by remember(body) { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (isOpen) {
                            Modifier.verticalScroll(rememberScrollState())
                        } else {
                            Modifier
                        },
                    ),
            ) {
                val lines = if (isOpen) {
                    Int.MAX_VALUE
                } else {
                    BODY_LINES
                }
                if (isCode) {
                    DsText(
                        text = breakable,
                        style = typography.code,
                        color = colors.content01,
                        maxLines = lines,
                        overflow = TextOverflow.Clip,
                        onTextLayout = { layout ->
                            if (!isOpen && layout.hasVisualOverflow) {
                                isCut = true
                            }
                        },
                    )
                } else {
                    DsText(
                        text = body,
                        style = typography.body,
                        color = colors.content02,
                        maxLines = lines,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { layout ->
                            if (!isOpen && layout.hasVisualOverflow) {
                                isCut = true
                            }
                        },
                    )
                }
            }
            if (isDesk && (isCut || isOpen)) {
                DsAskFold(
                    isOpen = isOpen,
                    onToggle = { isOpen = !isOpen },
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        }
        if (elsewhere != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(
                        if (density == DsDensity.Touch) {
                            DsTheme.frame.key
                        } else {
                            DsTheme.frame.keyDesk
                        },
                    ),
                horizontalArrangement = Arrangement.spacedBy(
                    space = DsTheme.space.space8,
                    alignment = Alignment.CenterHorizontally,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsIcon(
                    icon = Lucide.Smartphone,
                    contentDescription = null,
                    size = DsTheme.size.iconMd,
                    tint = colors.content02,
                )
                DsText(text = elsewhere, style = typography.label, color = colors.content02, maxLines = 1)
            }
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        ) {
            DsAnswerKey(
                label = dismiss.label,
                onClick = dismiss.onClick,
                emphasis = DsButtonEmphasis.secondary,
                modifier = Modifier.weight(1f),
                density = density,
                isBusy = dismiss.isBusy,
                isEnabled = dismiss.isEnabled,
            )
            DsAnswerKey(
                label = go.label,
                onClick = go.onClick,
                emphasis = if (isChoice) {
                    DsButtonEmphasis.secondary
                } else {
                    DsButtonEmphasis.primary
                },
                modifier = Modifier.weight(1f),
                density = density,
                isBusy = go.isBusy,
                isEnabled = go.isEnabled,
            )
        }
    }
}

private const val BODY_LINES = 2

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsAskCardPreviewProvider::class) sample: DsAskCardPreview) {
    val frame = DsTheme.frame
    val height = when (sample.density) {
        DsDensity.Touch -> frame.zoneNeeds
        DsDensity.Desk -> frame.zoneNeedsDesk
    }.withFontScale() - DsTheme.space.space8

    Box(modifier = Modifier.height(height)) {
        DsAskCard(
            task = sample.task,
            hue = sample.huePlace?.let { place -> DsTheme.colors.hue(place) },
            where = sample.where,
            age = sample.age,
            title = sample.title,
            body = sample.body,
            dismiss = DsAskKey(label = sample.dismiss, onClick = {}),
            go = DsAskKey(label = sample.go, onClick = {}, isBusy = sample.isBusy),
            isCode = sample.isCode,
            isChoice = sample.isChoice,
            isCountdown = sample.isCountdown,
            density = sample.density,
        )
    }
}
