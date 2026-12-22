package io.thernal.otto.desktop.desk

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import java.awt.Cursor

/**
 * A pane's border to drag: an [HIT]-wide hit area over the border's own hairline, which stays as it is. While the pointer
 * is over it or it is dragged, a 2 dp line in the interactive colour is drawn over the hairline and the cursor is the
 * horizontal resize one. [onDrag] gets the pane's width in dp as dragging would make it, from [width] — the pane's
 * current width — and `sign` says which way grows it: +1 when dragging right widens the pane, -1 when it narrows it.
 * A double click calls [onReset]; [onDragEnd] says the drag let go.
 */
@Composable
internal fun DeskSplitter(
    width: Dp,
    sign: Int,
    onDrag: (Dp) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    onDragEnd: () -> Unit = {},
) {
    val source = remember { MutableInteractionSource() }
    val isHovered by source.collectIsHoveredAsState()
    var isDragging by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(width)
    val line = DsTheme.colors.interactive01
    val move by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onDragEnd)
    val reset by rememberUpdatedState(onReset)
    Box(
        modifier = modifier
            .width(HIT)
            .fillMaxHeight()
            .hoverable(source)
            .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { reset() }) }
            .pointerInput(sign) {
                var raw = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragging = true
                        raw = current.toPx()
                    },
                    onDragEnd = {
                        isDragging = false
                        end()
                    },
                    onDragCancel = {
                        isDragging = false
                        end()
                    },
                    onHorizontalDrag = { _, delta ->
                        raw += delta * sign
                        move((raw / density).dp)
                    },
                )
            }
            .drawBehind {
                if (isHovered || isDragging) {
                    val stroke = ACTIVE.toPx()
                    drawLine(line, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), stroke)
                }
            },
    )
}

private val HIT = 8.dp
private val ACTIVE = 2.dp
