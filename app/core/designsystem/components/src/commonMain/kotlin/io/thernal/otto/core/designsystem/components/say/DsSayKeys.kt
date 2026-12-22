package io.thernal.otto.core.designsystem.components.say

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/**
 * A say's keys on a touch screen, as the design lays them (`flex: 1 0 auto`): in rows, each key at its own width
 * and every row's room left shared alike among its keys, so a row ends at the edge. Without a width to fill they keep
 * their own.
 */
@Composable
internal fun DsSayKeys(
    gap: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val space = gap.roundToPx()
        val room = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            Int.MAX_VALUE
        }
        val natural = measurables.map { measurable ->
            measurable.maxIntrinsicWidth(height = Constraints.Infinity).coerceAtMost(room)
        }
        val rows = mutableListOf<MutableList<Int>>()
        var taken = 0
        natural.forEachIndexed { index, width ->
            val row = rows.lastOrNull()
            if (row == null || taken + space + width > room) {
                rows += mutableListOf(index)
                taken = width
            } else {
                row += index
                taken += space + width
            }
        }
        val placeables = arrayOfNulls<Placeable>(measurables.size)
        rows.forEach { row ->
            val left = if (constraints.hasBoundedWidth) {
                room - row.sumOf { index -> natural[index] } - space * (row.size - 1)
            } else {
                0
            }
            val share = left / row.size
            row.forEachIndexed { at, index ->
                val extra = if (at == row.lastIndex) {
                    left - share * row.lastIndex
                } else {
                    share
                }
                placeables[index] = measurables[index].measure(Constraints.fixedWidth(natural[index] + extra))
            }
        }
        val heights = rows.map { row -> row.maxOf { index -> placeables.getValue(index).height } }
        val width = if (constraints.hasBoundedWidth) {
            room
        } else {
            rows.maxOfOrNull { row ->
                row.sumOf { index ->
                    placeables.getValue(
                        index,
                    ).width
                } + space * row.lastIndex
            } ?: 0
        }
        val height = heights.sum() + space * (rows.size - 1).coerceAtLeast(0)
        layout(width = width, height = height) {
            var y = 0
            rows.forEachIndexed { line, row ->
                var x = 0
                row.forEach { index ->
                    val placeable = placeables.getValue(index)
                    placeable.placeRelative(x = x, y = y + (heights[line] - placeable.height) / 2)
                    x += placeable.width + space
                }
                y += heights[line] + space
            }
        }
    }
}

private fun Array<Placeable?>.getValue(index: Int): Placeable = checkNotNull(this[index])
