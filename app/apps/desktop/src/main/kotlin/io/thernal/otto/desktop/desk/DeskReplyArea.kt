@file:OptIn(ExperimentalFoundationApi::class)

package io.thernal.otto.desktop.desk

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.text.LocalTextContextMenu
import androidx.compose.foundation.text.TextContextMenu
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Reply
import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

/**
 * [content] — one message — that can be answered: a reply key at its top end corner while the pointer is over it, and
 * a right-click menu with Reply and Copy. With words selected inside the message the menu offers **Reply to
 * selection** and Copy for the selection: the menu is the text selection's own ([LocalTextContextMenu], which the
 * [SelectionContainer] here and the markdown's inner ones ask), so [TextContextMenu.TextManager.selectedText] is
 * what the owner chose. [isFlashing] marks the message a quote led to; the mark fades out over 1.2 s.
 */
@Composable
internal fun DeskReplyArea(
    message: DeskMessage,
    isFlashing: Boolean,
    onReply: (ChatReplyTo) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = DsTheme.colors
    val flash by animateFloatAsState(
        targetValue = if (isFlashing) FLASH else 0f,
        animationSpec = if (isFlashing) snap() else tween(FLASH_MS),
        label = "flash",
    )
    val shell = modifier.drawBehind {
        if (flash > 0f) {
            drawRoundRect(color = colors.interactive01.copy(alpha = flash), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()))
        }
    }
    val whole = message.toQuote()
    if (whole == null) {
        Box(modifier = shell) { content() }
        return
    }
    val menu = remember(message, onReply) { replyMenu(message, onReply) }
    val hover = remember { MutableInteractionSource() }
    val isHovered by hover.collectIsHoveredAsState()
    Box(modifier = shell.hoverable(hover)) {
        CompositionLocalProvider(LocalTextContextMenu provides menu) {
            SelectionContainer { content() }
        }
        if (isHovered) {
            DsIconButton(
                icon = Lucide.Reply,
                contentDescription = "Reply",
                onClick = { onReply(whole) },
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
                density = DsDensity.Desk,
                tooltip = "Reply",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = KEY_RISE)
                    .background(colors.background01, DsTheme.rounding.radiusPill)
                    .border(DsTheme.borderWidth.hairline, colors.border01, DsTheme.rounding.radiusPill),
            )
        }
    }
}

/** The text menu of a message: Reply (to the selection when there is one) and Copy. */
private fun replyMenu(message: DeskMessage, onReply: (ChatReplyTo) -> Unit): TextContextMenu = object : TextContextMenu {
    @Composable
    override fun Area(textManager: TextContextMenu.TextManager, state: ContextMenuState, content: @Composable () -> Unit) {
        ContextMenuArea(items = { items(textManager) }, state = state, enabled = true, content = content)
    }

    private fun items(textManager: TextContextMenu.TextManager): List<ContextMenuItem> {
        val selected = textManager.selectedText.text
        val part = if (selected.isBlank()) null else message.toQuote(selected)
        return buildList {
            part?.let { add(ContextMenuItem(REPLY_TO_SELECTION) { onReply(it) }) }
            message.toQuote()?.let { whole -> add(ContextMenuItem(REPLY) { onReply(whole) }) }
            add(ContextMenuItem(COPY) { copyToClipboard(if (part != null) selected else message.copyText()) })
        }
    }
}

/** What Copy puts on the clipboard for the whole message: its words, else its first file's name. */
private fun DeskMessage.copyText(): String = text.ifBlank { attachments.firstOrNull()?.name.orEmpty() }

private fun copyToClipboard(text: String) {
    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
}

private const val REPLY = "Reply"
private const val REPLY_TO_SELECTION = "Reply to selection"
private const val COPY = "Copy"
private const val FLASH = 0.28f
private const val FLASH_MS = 1_200
private val KEY_RISE = (-10).dp
