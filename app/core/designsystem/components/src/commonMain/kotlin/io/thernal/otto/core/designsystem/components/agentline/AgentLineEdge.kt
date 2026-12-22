package io.thernal.otto.core.designsystem.components.agentline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.isFaded
import io.thernal.otto.core.designsystem.components.state.tone
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The colour edge at an agent row's start: a solid bar in the state's colour, a dashed line for a faded one. */
@Composable
internal fun AgentLineEdge(
    state: DsAgentState,
    modifier: Modifier = Modifier,
) {
    val frame = DsTheme.frame
    val edge = state.tone().edge
    val base = modifier
        .width(frame.meter)
        .fillMaxHeight()
        .padding(vertical = DsTheme.space.space2)

    if (state.isFaded) {
        val stroke = frame.ringStroke
        Box(
            modifier = base.drawBehind {
                val width = stroke.toPx()
                val x = size.width / 2
                drawLine(
                    color = edge,
                    start = Offset(x = x, y = 0f),
                    end = Offset(x = x, y = size.height),
                    strokeWidth = width,
                    pathEffect = PathEffect.dashPathEffect(intervals = floatArrayOf(width * DASH, width * DASH)),
                )
            },
        )
    } else {
        Box(modifier = base.background(color = edge, shape = RoundedCornerShape(frame.meterCap)))
    }
}

private const val DASH = 2f
