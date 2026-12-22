package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.choices.DsChoice
import io.thernal.otto.core.designsystem.components.choices.DsChoices
import io.thernal.otto.core.designsystem.components.choices.DsChoicesCallbacks
import io.thernal.otto.core.designsystem.components.composer.DsComposer
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.whererow.DsWhereRow
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.desktop.Outcome
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch

/**
 * An agent's chat beside the column: its head, the row that says where it works and opens its facts, its transcript
 * ending at the point it waits at, and the input. The point's choices rise above the input: ↑ ↓ move, ↩ picks while
 * the input is empty, Esc hides them — at a stuck screen Esc goes to the screen. The input always goes to this agent.
 */
@Composable
internal fun DeskAgentPane(
    agent: DeskAgentItem?,
    chat: DeskAgentChat,
    actions: DeskActions,
    ui: DeskUi,
    modifier: Modifier = Modifier,
    agents: DeskAgents = DeskAgents(),
) {
    if (agent == null) {
        DeskPageColumn(modifier = modifier) {
            DsText(text = "This agent is gone.", color = DsTheme.colors.content02)
        }
        return
    }
    key(agent.ref) {
        AgentChat(agent, chat.takeIf { it.ref == agent.ref } ?: DeskAgentChat(), actions, ui, modifier, agents)
    }
}

@Composable
private fun AgentChat(
    agent: DeskAgentItem,
    chat: DeskAgentChat,
    actions: DeskActions,
    ui: DeskUi,
    modifier: Modifier,
    agents: DeskAgents,
) {
    val scope = rememberCoroutineScope()
    val space = DsTheme.space
    val point = deskPointOf(agent, chat.answers.size)
    val choices = point?.choices.orEmpty()
    var selected by remember(point?.id) {
        mutableStateOf(choices.indexOfFirst { it.isPick }.takeIf { it >= 0 })
    }
    var isHidden by remember(point?.id) { mutableStateOf(false) }
    val isRaised = choices.isNotEmpty() && !isHidden
    val draft = ui.draftOf(agent.ref)
    val files = ui.filesOf(agent.ref)
    val focus = remember { FocusRequester() }
    // The keys that answer are the input's: it takes the focus as choices rise.
    LaunchedEffect(point?.id) {
        if (choices.isNotEmpty()) {
            focus.requestFocus()
        }
    }
    val choose = { index: Int ->
        choices.getOrNull(index)?.let { choice -> scope.launch { actions.agent.onChoose(agent, choice.label) } }
        Unit
    }
    val escape = {
        if (point?.kind == DeskPointKind.Screen) {
            scope.launch { actions.agent.onEscape(agent) }
        } else {
            isHidden = true
        }
        Unit
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DsTheme.colors.background01)
            .deskFileTarget(files = files, ui = ui)
            .onPreviewKeyEvent { event ->
                if (!isRaised || event.type != KeyEventType.KeyDown || event.isCommandPressed()) {
                    return@onPreviewKeyEvent false
                }
                val isEmpty = draft.value.isBlank()
                val at = selected
                when {
                    event.key == Key.Escape -> escape()
                    isEmpty && event.key == Key.DirectionDown -> selected = at?.let { (it + 1) % choices.size } ?: 0
                    isEmpty && event.key == Key.DirectionUp ->
                        selected = at?.let { (it + choices.size - 1) % choices.size } ?: choices.lastIndex
                    isEmpty && at != null && (event.key == Key.Enter || event.key == Key.NumPadEnter) -> choose(at)
                    else -> return@onPreviewKeyEvent false
                }
                true
            },
    ) {
        DeskAgentHead(
            agent = agent,
            chat = chat,
            actions = actions,
            ui = ui,
            parent = agents.parentOf(agent.ref),
            subagents = agents.subagentsOf(agent.ref),
        )
        DsWhereRow(
            path = agent.path,
            label = "Agent info",
            onClick = { ui.info = agent.ref },
            density = DsDensity.Desk,
            worktreeDescription = "Own worktree".takeIf { agent.isWorktree },
            host = agents.computers.firstOrNull { it.id == agent.ref.macId }?.name,
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            DeskAgentThread(
                agent = agent,
                chat = chat,
                point = point,
                onEarlier = { scope.launch { actions.agent.onEarlier(agent) } },
                onKey = { label ->
                    if (label == CLOSE_KEY) {
                        ui.confirm = DeskAgentConfirm(agent.ref, isClose = true)
                    } else {
                        scope.launch { actions.agent.onChoose(agent, label) }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
            if (ui.isDropping) {
                DeskDropHint(modifier = Modifier.matchParentSize())
            }
        }
        chat.notice?.let {
            DeskNoticeLine(notice = it, onRetry = {}, onDismiss = actions.agent.onDismissNotice)
        }
        if (point != null && isRaised) {
            val isScreen = point.kind == DeskPointKind.Screen
            DsChoices(
                question = point.title,
                choices = choices.map { DsChoice(text = it.label, detail = it.sub, isPick = it.isPick) }.toImmutableList(),
                selected = selected,
                pickLabel = "Otto",
                callbacks = DsChoicesCallbacks(
                    onSelect = { index ->
                        selected = index
                        choose(index)
                    },
                    onEscape = escape,
                ),
                escapeLabel = "Esc".takeIf { isScreen },
                hint = "↑ ↓ ${enterName()} pick · Esc ${if (isScreen) "to its screen" else "hide"}",
                density = DsDensity.Desk,
            )
        }
        DeskComposer(
            draft = draft,
            files = files,
            placeholder = "Message ${agent.name}",
            onSend = {
                val words = draft.value
                val sent = files.toList()
                scope.launch {
                    // A failed send keeps the words and the files; what was added meanwhile stays too.
                    if (actions.agent.onSend(agent, words, sent) is Outcome.Done) {
                        if (draft.value == words) {
                            draft.value = ""
                        }
                        files.removeAll(sent)
                    }
                }
            },
            isSending = chat.isSending,
            focusRequester = focus,
            modifier = Modifier.padding(start = space.space16, end = space.space16, top = space.space12, bottom = space.space16),
        )
    }
}
