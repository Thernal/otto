package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The words being answered: an edge bar (in the accent), the author's line ([lead] and the author)
 * and the quote up to [maxLines] lines.
 */
@Composable
internal fun DeskQuoteBody(
    quote: ChatReplyTo,
    maxLines: Int,
    lead: String = "",
    textColor: Color = DsTheme.colors.content02,
    modifier: Modifier = Modifier,
) {
    val typography = DsTheme.typography
    val line = buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = typography.weights.bold)) { append(lead + quote.author.authorLabel()) }
    }
    Row(modifier = modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        Box(modifier = Modifier.fillMaxHeight().width(EDGE).background(DsTheme.colors.interactive02))
        Column(modifier = Modifier.weight(1f, fill = false)) {
            DsText(text = line, style = typography.caption, color = DsTheme.colors.content01, maxLines = 1, overflow = TextOverflow.Ellipsis)
            DsText(text = quote.text, style = typography.caption, color = textColor, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The chip above the composer's field: the quote in two lines at most and a key that cancels the reply. */
@Composable
internal fun DeskReplyChip(
    quote: ChatReplyTo,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(DsTheme.colors.background02, DsTheme.rounding.radiusXs)
            .padding(start = space.space8, top = space.space4, end = space.space4, bottom = space.space4),
        horizontalArrangement = Arrangement.spacedBy(space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeskQuoteBody(
            quote = quote,
            maxLines = CHIP_LINES,
            lead = "Replying to ",
            modifier = Modifier.weight(1f),
        )
        DsIconButton(
            icon = Lucide.X,
            contentDescription = "Cancel the reply",
            onClick = onClose,
            emphasis = DsButtonEmphasis.quiet,
            size = DsButtonSize.small,
            density = DsDensity.Desk,
            tooltip = "Cancel the reply  Esc",
        )
    }
}

/** The quote inside an owner's bubble, above its words; a press leads to the original message. */
@Composable
internal fun DeskBubbleQuote(
    quote: ChatReplyTo,
    ink: Color,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space
    DeskQuoteBody(
        quote = quote,
        maxLines = BUBBLE_LINES,
        textColor = ink.copy(alpha = QUOTE_INK),
        modifier = modifier
            .fillMaxWidth()
            .background(ink.copy(alpha = OVERLAY), DsTheme.rounding.radiusXs)
            .clickable(onClickLabel = "Show the message", onClick = onOpen)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = space.space8, vertical = space.space4),
    )
}

/**
 * The owner's bubble of a message that answers another: the same tonal bubble as [io.thernal.otto.core.designsystem.components.bubble.DsBubble]'s
 * owner's, with the quote at its top above the words and the time under them. A press on the quote asks [onOpenQuoted]
 * to lead to the original.
 */
@Composable
internal fun DeskQuotedBubble(
    message: DeskMessage,
    quote: ChatReplyTo,
    onOpenQuoted: (String) -> Unit,
) {
    val space = DsTheme.space
    val typography = DsTheme.typography
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSecondaryContainer
    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            modifier = Modifier
                .widthIn(max = maxWidth * OWNER_SHARE)
                .background(scheme.secondaryContainer, DsTheme.rounding.radiusMd)
                .padding(horizontal = space.space12, vertical = space.space8),
            verticalArrangement = Arrangement.spacedBy(space.space4),
        ) {
            DeskBubbleQuote(
                quote = quote,
                ink = ink,
                onOpen = { onOpenQuoted(quote.messageId) },
            )
            if (message.text.isNotBlank()) {
                DsText(text = message.text, style = typography.body, color = ink)
            }
            DsText(
                text = message.time,
                modifier = Modifier.fillMaxWidth().alpha(TIME_ALPHA),
                style = typography.captionNum.copy(lineHeight = typography.body.lineHeight),
                color = ink,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

private val EDGE = 2.dp
private const val OWNER_SHARE = 0.8f
private const val TIME_ALPHA = 0.72f
private const val CHIP_LINES = 2
private const val BUBBLE_LINES = 3
private const val QUOTE_INK = 0.72f
private const val OVERLAY = 0.08f
