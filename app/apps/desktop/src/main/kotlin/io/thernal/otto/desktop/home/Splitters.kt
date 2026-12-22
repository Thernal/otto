package io.thernal.otto.desktop.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import java.awt.Cursor
import kotlin.math.roundToInt

/**
 * A rule between two panes that the pointer drags: [onDrag] gets the pixels moved, [onDone] when it lets go. Its own
 * width ([RULE_HIT]) is where it is grabbed, outside a terminal's view (which would take the pointer); the line stands at
 * [line] in it, lit in the accent while it is hovered or dragged.
 */
@Composable
fun DragRule(
    onDrag: (Float) -> Unit,
    modifier: Modifier = Modifier,
    isVertical: Boolean = true,
    line: Alignment = Alignment.Center,
    onDone: () -> Unit = {},
) {
    val colors = OtTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val isDragged by interaction.collectIsDraggedAsState()
    val drag by rememberUpdatedState(onDrag)
    val state = rememberDraggableState { delta -> drag(delta) }
    val cursor = PointerIcon(Cursor(if (isVertical) Cursor.E_RESIZE_CURSOR else Cursor.N_RESIZE_CURSOR))
    val lineColor = if (isHovered || isDragged) colors.interactive01 else colors.border01
    Box(
        modifier
            .then(if (isVertical) Modifier.width(RULE_HIT).fillMaxHeight() else Modifier.height(RULE_HIT).fillMaxWidth())
            .hoverable(interaction)
            .pointerHoverIcon(cursor)
            .draggable(
                state = state,
                orientation = if (isVertical) Orientation.Horizontal else Orientation.Vertical,
                interactionSource = interaction,
                onDragStopped = { onDone() },
            ),
    ) {
        Box(
            Modifier
                .align(line)
                .then(
                    if (isVertical) {
                        Modifier.width(if (isHovered || isDragged) 2.dp else 1.dp).fillMaxHeight()
                    } else {
                        Modifier.height(if (isHovered || isDragged) 2.dp else 1.dp).fillMaxWidth()
                    },
                )
                .background(lineColor),
        )
    }
}

/** A section of [SectionStack]: its head, always there, and its body, shown while it is open. */
class StackSection(
    val key: String,
    val isOpen: Boolean,
    val head: @Composable () -> Unit,
    val body: @Composable () -> Unit,
)

/**
 * The left column's sections, one under another: every head always shown, the open bodies sharing the height left by
 * their shares, a fold sliding them open and shut. Between two sections a rule the pointer drags moves height from the
 * open one above to the open one below; [onShares] keeps what it was dragged to.
 */
@Composable
fun SectionStack(
    sections: List<StackSection>,
    shares: Map<String, Float>,
    onShares: (Map<String, Float>) -> Unit,
    modifier: Modifier = Modifier,
    onDone: () -> Unit = {},
) {
    val opens = sections.map { section ->
        animateFloatAsState(if (section.isOpen) 1f else 0f, animationSpec = tween(FOLD_MS), label = "fold ${section.key}")
    }
    val heightOf = remember { intArrayOf(0) }
    val current by rememberUpdatedState(shares)
    val drag = { index: Int, delta: Float ->
        val above = (index downTo 0).firstOrNull { sections[it].isOpen }
        val below = (index + 1 until sections.size).firstOrNull { sections[it].isOpen }
        if (above != null && below != null && heightOf[0] > 0) {
            val open = sections.filter { it.isOpen }
            val total = open.sumOf { (current[it.key] ?: 1f).toDouble() }.toFloat()
            val moved = delta / heightOf[0] * total
            val a = sections[above].key
            val b = sections[below].key
            val least = total * LEAST_SHARE
            val shareA = (current[a] ?: 1f) + moved
            val shareB = (current[b] ?: 1f) - moved
            if (shareA >= least && shareB >= least) onShares(current + mapOf(a to shareA, b to shareB))
        }
    }
    Layout(
        modifier = modifier,
        content = {
            sections.forEach { section ->
                Box { section.head() }
                Box(Modifier.clipToBounds()) {
                    if (section.isOpen || opens[sections.indexOf(section)].value > 0f) section.body()
                }
            }
            sections.indices.drop(1).forEach { index ->
                DragRule(onDrag = { delta -> drag(index - 1, delta) }, isVertical = false, onDone = onDone)
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val heads = sections.indices.map { measurables[it * 2].measure(Constraints(maxWidth = width, minWidth = width)) }
        val left = (constraints.maxHeight - heads.sumOf { it.height }).coerceAtLeast(0)
        heightOf[0] = left
        val weights = sections.mapIndexed { index, section -> (shares[section.key] ?: 1f) * opens[index].value }
        val sum = weights.sum()
        val bodies = sections.indices.map { index ->
            val height = if (sum <= 0f) 0 else (left * weights[index] / sum).roundToInt()
            measurables[index * 2 + 1].measure(Constraints.fixed(width, height))
        }
        val rules = measurables.drop(sections.size * 2).map { it.measure(Constraints(maxWidth = width, minWidth = width)) }
        layout(width, constraints.maxHeight) {
            var y = 0
            val tops = IntArray(sections.size)
            sections.indices.forEach { index ->
                tops[index] = y
                heads[index].place(0, y)
                y += heads[index].height
                bodies[index].place(0, y)
                y += bodies[index].height
            }
            rules.forEachIndexed { index, rule -> rule.place(0, tops[index + 1] - rule.height / 2) }
        }
    }
}

/** How wide a dragged rule is where the pointer takes it. */
val RULE_HIT = 6.dp

private const val FOLD_MS = 200

/** No open section is dragged under this share of the column. */
private const val LEAST_SHARE = 0.12f
