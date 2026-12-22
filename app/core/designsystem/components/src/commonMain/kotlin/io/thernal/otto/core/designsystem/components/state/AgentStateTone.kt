package io.thernal.otto.core.designsystem.components.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CirclePause
import com.composables.icons.lucide.Hand
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircleQuestionMark
import com.composables.icons.lucide.Power
import com.composables.icons.lucide.ShieldAlert
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.WifiOff
import io.thernal.otto.core.designsystem.foundation.color.working
import io.thernal.otto.core.designsystem.foundation.color.workingText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A state's colours: its [mark] and [edge], and its [word], a step darker where the mark's colour is too light for text. */
@Immutable
internal data class AgentStateTone(
    val mark: Color,
    val word: Color,
    val edge: Color,
)

/**
 * Teal moves (or waits to go on), amber needs you, red failed, green finished and not looked at, grey rests; a closed agent or an offline
 * computer has no colour at all.
 */
@Composable
internal fun DsAgentState.tone(): AgentStateTone {
    val colors = DsTheme.colors
    return when (this) {
        DsAgentState.Working, DsAgentState.Pending ->
            AgentStateTone(mark = colors.working, word = colors.workingText, edge = colors.working)

        DsAgentState.Asks, DsAgentState.Permission, DsAgentState.Stuck ->
            AgentStateTone(mark = colors.attention, word = colors.attention, edge = colors.attention)

        DsAgentState.Failed -> AgentStateTone(mark = colors.danger, word = colors.danger, edge = colors.danger)

        DsAgentState.Finished -> AgentStateTone(mark = colors.finished, word = colors.finished, edge = colors.finished)

        DsAgentState.Stopped, DsAgentState.Done ->
            AgentStateTone(mark = colors.content02, word = colors.content02, edge = colors.border03)

        DsAgentState.Closed, DsAgentState.Offline ->
            AgentStateTone(mark = colors.content03, word = colors.content02, edge = colors.border03)
    }
}

/** The state's mark; `null` for [DsAgentState.Working], whose mark is a turning arc. */
internal val DsAgentState.icon: ImageVector?
    get() = when (this) {
        DsAgentState.Working -> null
        DsAgentState.Pending -> Lucide.Hourglass
        DsAgentState.Asks -> Lucide.MessageCircleQuestionMark
        DsAgentState.Permission -> Lucide.ShieldAlert
        DsAgentState.Stuck -> Lucide.Hand
        DsAgentState.Failed -> Lucide.TriangleAlert
        DsAgentState.Finished -> Lucide.CircleCheck
        DsAgentState.Stopped -> Lucide.CirclePause
        DsAgentState.Done -> Lucide.Check
        DsAgentState.Closed -> Lucide.Power
        DsAgentState.Offline -> Lucide.WifiOff
    }

/** A closed agent and an offline computer's agent fade: they are there to read, not to wait on. */
internal val DsAgentState.isFaded: Boolean
    get() = this == DsAgentState.Closed || this == DsAgentState.Offline
