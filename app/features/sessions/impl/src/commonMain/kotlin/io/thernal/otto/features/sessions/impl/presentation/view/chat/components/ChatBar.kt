package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_clear
import otto.features.sessions.impl.generated.resources.chat_close
import otto.features.sessions.impl.generated.resources.chat_copy_branch
import otto.features.sessions.impl.generated.resources.chat_more
import otto.features.sessions.impl.generated.resources.chat_new_agent
import otto.features.sessions.impl.generated.resources.chat_phase_asks
import otto.features.sessions.impl.generated.resources.chat_phase_done
import otto.features.sessions.impl.generated.resources.chat_phase_failed
import otto.features.sessions.impl.generated.resources.chat_phase_gone
import otto.features.sessions.impl.generated.resources.chat_phase_idle
import otto.features.sessions.impl.generated.resources.chat_phase_pending
import otto.features.sessions.impl.generated.resources.chat_phase_permission
import otto.features.sessions.impl.generated.resources.chat_phase_stuck
import otto.features.sessions.impl.generated.resources.chat_phase_working
import otto.features.sessions.impl.generated.resources.chat_started_by
import otto.features.sessions.impl.generated.resources.chat_stop
import otto.features.sessions.impl.generated.resources.chat_back_to
import otto.features.sessions.impl.generated.resources.chat_subagents_key
import otto.features.sessions.impl.generated.resources.chat_subagents_tail_done
import otto.features.sessions.impl.generated.resources.chat_subagents_tail_running
import otto.features.sessions.impl.generated.resources.chat_subagents_tail_running_done
import otto.features.sessions.impl.generated.resources.chat_subagents_tail_waiting_many
import otto.features.sessions.impl.generated.resources.chat_subagents_tail_waiting_one
import otto.features.sessions.impl.generated.resources.sessions_back
import com.composables.icons.lucide.Archive
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Square
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.clipboard.rememberDsCopyText
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.components.state.DsStateSaid
import io.thernal.otto.core.designsystem.components.subagents.DsSubagentsKey
import io.thernal.otto.core.designsystem.components.subagents.DsSubagentsStatus
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.OverlayDropdown
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.isWaiting
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.runningCount
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toDsAgentState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toSubagentsStatus
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.waitingCount
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatSubagent
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * [state]: what the agent does, `null` until its computer says; [isEnded]: its session is gone. [about]: what it waits on. [subagents] are the
 * agents it started: with any, the head has the key that opens them.
 */
internal data class ChatBarState(
    val name: String,
    val state: SessionState?,
    val isEnded: Boolean,
    val model: String?,
    val parentName: String?,
    val branch: String?,
    val subagents: ImmutableList<ChatSubagent> = persistentListOf(),
    val canStop: Boolean = false,
    val about: String? = null,
)

@Immutable
internal data class ChatBarCallbacks(
    val onBack: () -> Unit,
    val onClear: () -> Unit,
    val onClose: () -> Unit,
    val onNewAgent: () -> Unit,
    val onSubagents: () -> Unit,
    val onStop: () -> Unit,
)

/**
 * The agent's head, of one height whatever it says: its name, and under it one line led by its state said — mark and
 * word in the state's colour — then the model or who started it, ending in an ellipsis. What is done to the agent is
 * under the last key.
 */
@Composable
internal fun ChatBar(
    state: State<ChatBarState>,
    callbacks: ChatBarCallbacks,
    modifier: Modifier = Modifier,
) {
    val bar = state.value
    val space = DsTheme.space
    val word = stringResource(bar.word())

    DsAppBar(
        modifier = modifier,
        navigation = {
            DsIconButton(
                icon = Lucide.ArrowLeft,
                contentDescription = bar.parentName?.let { parent -> stringResource(Res.string.chat_back_to, parent) }
                    ?: stringResource(Res.string.sessions_back),
                onClick = callbacks.onBack,
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
            )
        },
    ) {
        Column(
            modifier = Modifier.weight(1f).height(DsTheme.frame.barTop.withFontScale()),
            verticalArrangement = Arrangement.Center,
        ) {
            DsText(
                text = bar.name,
                style = DsTheme.typography.heading,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(space.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsStateSaid(
                    state = bar.state.toDsAgentState(isEnded = bar.isEnded),
                    word = word,
                    style = DsTheme.typography.caption,
                )
                val rest = listOfNotNull(
                    bar.about.takeIf { !bar.isEnded },
                    bar.model.takeIf { bar.parentName == null },
                    bar.parentName?.let { parent -> stringResource(Res.string.chat_started_by, parent) },
                )
                if (rest.isNotEmpty()) {
                    DsText(
                        text = rest.joinToString(separator = DETAIL_SEPARATOR, prefix = DETAIL_LEAD),
                        modifier = Modifier.weight(weight = 1f, fill = false),
                        style = DsTheme.typography.caption,
                        color = DsTheme.colors.content02,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (bar.subagents.isNotEmpty()) {
            ChatSubagentsKey(subagents = bar.subagents, onOpen = callbacks.onSubagents)
        }
        if (bar.state != null) {
            ChatMenu(branch = bar.branch, isEnded = bar.isEnded, canStop = bar.canStop, callbacks = callbacks)
        }
    }
}

/** The people mark and how many agents it started; says aloud which one asks, or how many work. */
@Composable
private fun ChatSubagentsKey(
    subagents: ImmutableList<ChatSubagent>,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val waiting = subagents.waitingCount()
    val status = subagents.toSubagentsStatus()
    val running = subagents.runningCount()
    val tail = when (status) {
        DsSubagentsStatus.Waiting -> if (waiting == 1) {
            val one = subagents.first { subagent -> subagent.state.isWaiting() }
            stringResource(Res.string.chat_subagents_tail_waiting_one, one.name)
        } else {
            stringResource(Res.string.chat_subagents_tail_waiting_many, waiting)
        }

        DsSubagentsStatus.Running -> {
            val done = subagents.size - running
            if (done > 0) {
                stringResource(Res.string.chat_subagents_tail_running_done, running, done)
            } else {
                stringResource(Res.string.chat_subagents_tail_running, running)
            }
        }

        DsSubagentsStatus.Done -> stringResource(Res.string.chat_subagents_tail_done)
    }

    DsSubagentsKey(
        count = subagents.size,
        waiting = waiting,
        status = status,
        contentDescription = pluralStringResource(
            Res.plurals.chat_subagents_key,
            subagents.size,
            subagents.size,
            tail,
        ),
        onOpen = onOpen,
        modifier = modifier,
    )
}

/**
 * Stopping the turn is there while the agent works in tmux; clearing and closing need a session that is still there;
 * its branch can be copied after.
 */
@Composable
private fun ChatMenu(
    branch: String?,
    isEnded: Boolean,
    canStop: Boolean,
    callbacks: ChatBarCallbacks,
) {
    var isOpen by remember { mutableStateOf(false) }
    val copy = rememberDsCopyText()

    OverlayDropdown(
        isExpanded = isOpen,
        onExpandedChange = { isExpanded -> isOpen = isExpanded },
        menuContent = {
            Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = DsTheme.space.space4)) {
                if (canStop) {
                    DsMenuItem(
                        text = stringResource(Res.string.chat_stop),
                        icon = Lucide.Square,
                        onClick = {
                            isOpen = false
                            callbacks.onStop()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                DsMenuItem(
                    text = stringResource(Res.string.chat_clear),
                    icon = Lucide.RotateCcw,
                    onClick = {
                        isOpen = false
                        callbacks.onClear()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    isEnabled = !isEnded,
                )
                DsMenuItem(
                    text = stringResource(Res.string.chat_close),
                    icon = Lucide.Archive,
                    onClick = {
                        isOpen = false
                        callbacks.onClose()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    isEnabled = !isEnded,
                )
                DsMenuItem(
                    text = stringResource(Res.string.chat_new_agent),
                    icon = Lucide.Plus,
                    onClick = {
                        isOpen = false
                        callbacks.onNewAgent()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (branch != null) {
                    DsMenuItem(
                        text = stringResource(Res.string.chat_copy_branch),
                        icon = Lucide.Copy,
                        onClick = {
                            isOpen = false
                            copy(branch)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        placement = OverlayPlacement.BottomEnd,
        isWidthMatchingAnchor = false,
        isToggledByAnchor = false,
    ) {
        DsIconButton(
            icon = Lucide.EllipsisVertical,
            contentDescription = stringResource(Res.string.chat_more),
            onClick = { isOpen = !isOpen },
            emphasis = DsButtonEmphasis.quiet,
            size = DsButtonSize.small,
        )
    }
}

private fun ChatBarState.word(): StringResource {
    if (isEnded) {
        return Res.string.chat_phase_gone
    }
    return when (state) {
        SessionState.Working -> Res.string.chat_phase_working
        SessionState.Pending -> Res.string.chat_phase_pending
        SessionState.Asks -> Res.string.chat_phase_asks
        SessionState.Permission -> Res.string.chat_phase_permission
        SessionState.Stuck -> Res.string.chat_phase_stuck
        SessionState.Idle -> Res.string.chat_phase_idle
        SessionState.Done -> Res.string.chat_phase_done
        SessionState.Failed -> Res.string.chat_phase_failed
        null -> Res.string.chat_phase_gone
    }
}

private const val DETAIL_SEPARATOR = " · "
private const val DETAIL_LEAD = "· "

@DsPreview
@Composable
private fun Preview() {
    ChatBar(
        state = rememberUpdatedState(
            ChatBarState(
                name = "Notification taps",
                state = SessionState.Asks,
                isEnded = false,
                model = "Opus 5.5",
                parentName = null,
                branch = "feat/notify-landing",
                subagents = persistentListOf(
                    ChatSubagent(id = "s1", name = "Tablet layout", state = SessionState.Asks, line = null),
                    ChatSubagent(id = "s2", name = "Deep link routes", state = SessionState.Working, line = null),
                ),
            ),
        ),
        callbacks = ChatBarCallbacks(
            onBack = {},
            onClear = {},
            onClose = {},
            onNewAgent = {},
            onSubagents = {},
            onStop = {},
        ),
    )
}
