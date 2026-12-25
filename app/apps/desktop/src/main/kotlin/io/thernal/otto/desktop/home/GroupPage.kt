package io.thernal.otto.desktop.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.Columns2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquareText
import com.composables.icons.lucide.PanelRight
import com.composables.icons.lucide.Plus
import io.thernal.otto.core.designsystem.components.ot.OtBar
import io.thernal.otto.core.designsystem.components.ot.OtBarMeta
import io.thernal.otto.core.designsystem.components.ot.OtBarTitle
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.components.ot.OtState
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.components.ot.OtText
import io.thernal.otto.core.designsystem.components.ot.otBottomRule
import io.thernal.otto.core.designsystem.components.ot.otKeyHint
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType
import io.thernal.otto.desktop.reply.Replies
import io.thernal.otto.desktop.reply.ReplyActions
import io.thernal.otto.desktop.reply.ReplyPage

/** The stats key at a bar's end: the computers and accounts at the right, shown or not. */
@Composable
fun StatsKey(state: HomeState) {
    OtIconButton(
        Lucide.PanelRight,
        "Computers and accounts",
        onClick = state::toggleStats,
        isOn = state.isStatsShown,
        tooltip = HomeChords.Stats.after("Computers and accounts"),
        modifier = Modifier.otKeyHint(HomeChords.Stats.label()),
    )
}

/** The terminal of [group] shown: the one chosen, else the one that needs the owner most. */
fun shownTab(group: HomeGroup, state: HomeState): HomeTerm? = group.terms.firstOrNull { it.key == state.tabOf[group.key] } ?: group.top

/** The terminal at the right of the one shown, when two stand side by side. */
private fun secondTab(group: HomeGroup, state: HomeState): HomeTerm? =
    state.splitOf[group.key]?.let { key -> group.terms.firstOrNull { it.key == key } }?.takeIf { it != shownTab(group, state) }

/** Puts the shown terminal and the next one side by side, or the shown one alone again. */
fun toggleSplit(group: HomeGroup, state: HomeState) {
    if (secondTab(group, state) != null) {
        state.splitOf.remove(group.key)
    } else {
        val shown = shownTab(group, state)
        group.terms.firstOrNull { it.key != shown?.key }?.let { state.splitOf[group.key] = it.key }
    }
}

/**
 * A project's page: the terminal chosen in the column, plain, under a bar with its name, Later and Done when they mean
 * something, and the keys that open another; two stand side by side when asked.
 */
@Composable
fun GroupPage(
    group: HomeGroup,
    data: HomeData,
    state: HomeState,
    terminals: TermHost,
    replies: Replies,
    modifier: Modifier = Modifier,
) {
    val current = shownTab(group, state)
    val second = secondTab(group, state)
    val look = current?.let { t -> data.looks.firstOrNull { it.term?.key == t.key } }
    // The terminal shown stays the one shown when another comes to need the owner more.
    LaunchedEffect(group.key, current?.key) {
        if (current != null) state.tabOf[group.key] = current.key
    }
    ReadWhileShown(listOfNotNull(current, second), state)
    val isReplyShown = current != null && state.shownReply == current.key
    val waiting = current?.let(replies::of)?.unsent.orEmpty().size
    // A newer answer takes the page's place, unless the one there has comments that wait.
    LaunchedEffect(current?.key, current?.finishedAt, isReplyShown) { if (current != null && isReplyShown) replies.read(current) }
    Column(modifier.fillMaxSize()) {
        OtBar {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (current != null) {
                    Box(Modifier.padding(start = OtSpace.s8)) { OtState(current.state) }
                }
                OtBarTitle(current?.title ?: group.name, Modifier.weight(1f, fill = false))
                val where = listOfNotNull(current?.computer, group.name.takeIf { current != null }, current?.repo?.takeIf { group.hasRepos })
                if (where.isNotEmpty()) OtBarMeta(where.joinToString(" · "), isMono = false)
            }
            (current?.branch ?: group.branch)?.let { OtBarMeta(it, Modifier.widthIn(max = BRANCH_MAX)) }
            if (group.hiddenTerms.isNotEmpty()) {
                OtButton(
                    "${group.hiddenTerms.size} hidden",
                    onClick = { state.unhide(group.hiddenTerms.map { it.key }) },
                    emphasis = OtEmphasis.Ghost,
                    tooltip = HomeChords.ClosedTabs.after("Show again: " + group.hiddenTerms.joinToString { it.title }),
                    modifier = Modifier.otKeyHint(HomeChords.ClosedTabs.label()),
                )
            }
            if (current != null && current.canWait) {
                val isLater = current.state == OtStateKind.Later
                OtIconButton(
                    OtStateKind.Later.icon,
                    if (isLater) "Not for later" else "Later",
                    onClick = { toggleLater(current, data, state) },
                    isOn = isLater,
                    tooltip = HomeChords.Later.after(if (isLater) "Not for later" else "Later: waits behind the rest until you say done"),
                    modifier = Modifier.otKeyHint(HomeChords.Later.label()),
                )
            }
            if (current != null && waiting > 0 && !isReplyShown) {
                OtButton(
                    if (waiting == 1) "Send" else "Send all $waiting",
                    onClick = { replies.sendAll(current) },
                    emphasis = OtEmphasis.Primary,
                    tooltip = HomeChords.SendComments.after("Your comments on its reply, as one message"),
                    modifier = Modifier.otKeyHint(HomeChords.SendComments.label()),
                )
            }
            if (current != null && replies.isFor(current)) {
                OtIconButton(
                    Lucide.MessageSquareText,
                    "Comment on the reply",
                    onClick = { replies.toggle(group.key, current) },
                    isOn = isReplyShown,
                    tooltip = HomeChords.Reply.after(if (isReplyShown) "Back to the terminal" else "Comment on the reply"),
                    modifier = Modifier.otKeyHint(HomeChords.Reply.label()),
                )
            }
            if (look != null && look.canBeDone && !isReplyShown) {
                OtButton(
                    "Done",
                    onClick = { doneLook(look, data, state) },
                    emphasis = if (waiting > 0) OtEmphasis.Secondary else OtEmphasis.Primary,
                    tooltip = HomeChords.Done.after("Takes it out of Waiting, opens the next"),
                    modifier = Modifier.otKeyHint(HomeChords.Done.label()),
                )
            }
            if (group.terms.size > 1) {
                OtIconButton(
                    Lucide.Columns2,
                    "Side by side",
                    onClick = { toggleSplit(group, state) },
                    isOn = second != null,
                    tooltip = HomeChords.SideBySide.after("Side by side"),
                    modifier = Modifier.otKeyHint(HomeChords.SideBySide.label()),
                )
            }
            if (group.isHere) {
                OtIconButton(
                    Lucide.Plus,
                    "New terminal",
                    onClick = { state.newShell(group) },
                    tooltip = HomeChords.NewTerminal.after("New terminal"),
                    modifier = Modifier.otKeyHint(HomeChords.NewTerminal.label()),
                )
            }
            OtIconButton(
                Lucide.Bot,
                "New agent",
                onClick = { state.writeAgent(group) },
                tooltip = HomeChords.NewAgent.after("New agent"),
                modifier = Modifier.otKeyHint(HomeChords.NewAgent.label()),
            )
            StatsKey(state)
        }
        if (current == null) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(OtSpace.s8, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                OtButton("New agent", onClick = { state.writeAgent(group) }, emphasis = OtEmphasis.Primary)
                if (group.isHere) OtButton("New terminal", onClick = { state.newShell(group) }, emphasis = OtEmphasis.Secondary)
            }
            return@Column
        }
        val width = remember { intArrayOf(0) }
        Row(Modifier.fillMaxSize().onSizeChanged { width[0] = it.width }) {
            listOfNotNull(current, second).forEachIndexed { index, term ->
                if (index > 0) {
                    DragRule(
                        onDrag = { delta -> if (width[0] > 0) state.splitShare = (state.splitShare + delta / width[0]).coerceIn(SPLIT_LEAST, 1f - SPLIT_LEAST) },
                        onDone = state::saveSizes,
                    )
                }
                val share = if (second == null) 1f else if (index == 0) state.splitShare else 1f - state.splitShare
                Column(Modifier.weight(share).fillMaxHeight()) {
                    if (second != null) {
                        Row(
                            Modifier.fillMaxWidth().height(32.dp).otBottomRule(OtTheme.colors.border01).padding(horizontal = OtSpace.s16),
                            horizontalArrangement = Arrangement.spacedBy(OtSpace.s6),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OtState(term.state)
                            OtText(term.title, style = OtTheme.type.small.copy(color = OtTheme.colors.content05))
                        }
                    }
                    if (index == 0 && isReplyShown) {
                        ReplyPage(
                            reply = replies.of(term),
                            problem = replies.problemOf(term),
                            growth = state.textSize / HomeState.TEXT_SIZE,
                            actions = ReplyActions(onSendOne = { replies.sendOne(term, it) }, onSendAll = { replies.sendAll(term) }),
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    } else {
                        TermPane(
                            term,
                            group,
                            terminals,
                            Modifier.weight(1f).fillMaxWidth(),
                            isFocused = index == 0 && state.editing == null,
                            isHere = group.isHere,
                            onLine = if (replies.isFor(term)) { row -> replies.openAt(group.key, term, row) } else null,
                        )
                    }
                }
            }
        }
    }
}

/**
 * One terminal: attached here when it runs on this computer ([isHere]), else what is known of it. A line of it pressed
 * with the command key is [onLine]'s.
 */
@Composable
fun TermPane(
    term: HomeTerm,
    group: HomeGroup,
    terminals: TermHost,
    modifier: Modifier = Modifier,
    isFocused: Boolean = true,
    isHere: Boolean = true,
    onLine: ((String) -> Unit)? = null,
) {
    val search = rememberTermSearch(term.key, term.sessionId, term.cwd) { specOf(term, group) }
    val session = search.spec?.let { terminals.session(term.key, it) }
    if (session != null) {
        SideEffect { session.onLine = onLine }
        Box(modifier.background(OtTheme.colors.background02).padding(start = OtSpace.s8, top = OtSpace.s6)) {
            TerminalView(session, Modifier.fillMaxSize(), isFocused)
        }
    } else {
        Column(
            modifier.padding(OtSpace.s24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(OtSpace.s6, Alignment.CenterVertically),
        ) {
            BasicText(term.title, style = OtTheme.type.lead.copy(color = OtTheme.colors.content01, textAlign = TextAlign.Center))
            BasicText(
                when {
                    !isHere -> "Its terminal is on another computer."
                    search.spec != null -> "This terminal could not start."
                    search.isOver -> "It runs in no tmux window here, so its terminal cannot be shown."
                    else -> "Opening its terminal…"
                },
                style = OtTheme.type.body.copy(color = OtTheme.colors.content05, textAlign = TextAlign.Center),
            )
            if (term.now.isNotBlank()) {
                BasicText(term.now, style = OtTheme.type.code.copy(color = OtTheme.colors.content05, textAlign = TextAlign.Center))
            }
        }
    }
}

/** How [term] is shown as a terminal here; `null` when it cannot be. */
private fun specOf(term: HomeTerm, group: HomeGroup): TermSpec? = when (term.kind) {
    TermKind.Shell -> TermSpec.Shell(term.title, term.cwd ?: group.path, term.now.ifBlank { null })
    else -> term.sessionId?.let(PaneBook::paneOf)?.let { (socket, pane) -> TermSpec.Pane(term.title, socket, pane) }
}

/** The terminals a close of [key] means: those of [group] picked together when it is one of them, else [key]'s alone. */
fun tabsToClose(key: String, group: HomeGroup, state: HomeState): List<HomeTerm> {
    if ("t:$key" !in state.picked) return group.terms.filter { it.key == key }
    return group.terms.filter { "t:" + it.key in state.picked }
}

/** Asks to close [terms]: the shells close at once; when agents are among them, the window asks whether to archive them. */
fun requestClose(terms: List<HomeTerm>, groupKey: String?, state: HomeState, terminals: TermHost) {
    state.menu = null
    val (shells, agents) = terms.partition { it.kind == TermKind.Shell }
    shells.forEach { shell ->
        terminals.close(shell.key)
        state.dropShell(shell.key)
    }
    state.picked = emptyList()
    if (agents.isNotEmpty()) state.closeAsk = CloseAsk(agents, groupKey)
}

/** Takes the rows of [terms]' agents out of the column; they run on, and come back from their project. */
fun hideTabs(terms: List<HomeTerm>, state: HomeState, terminals: TermHost) {
    state.menu = null
    state.closeAsk = null
    terms.forEach { terminals.close(it.key) }
    val keys = terms.map { it.key }
    state.hide(keys)
    state.picked = emptyList()
    state.say(
        if (terms.size == 1) "Hidden: ${terms.single().title} keeps running" else "${terms.size} hidden: the agents keep running",
        undo = { state.unhide(keys) },
    )
}

/** Ends [terms]: a shell closes, an agent is closed and archived. */
fun archiveTerms(terms: List<HomeTerm>, state: HomeState, terminals: TermHost, controller: HomeController?) {
    state.menu = null
    state.closeAsk = null
    state.picked = emptyList()
    terms.forEach { term ->
        terminals.close(term.key)
        if (term.kind == TermKind.Shell) state.dropShell(term.key) else controller?.closeAgent(term)
    }
}

/** Says [look] done and opens the next thing that waits, if any. */
fun doneLook(look: HomeLook, data: HomeData, state: HomeState) {
    val isLater = look.kind == OtStateKind.Later
    sayDone(listOf(look), state)
    // What was put off is not brought up by what was not.
    openNext(look, if (isLater) data.looks - data.newLooks.toSet() else data.newLooks, data, state)
}

/** Takes [looks] out of Waiting, put off or not. */
fun sayDone(looks: List<HomeLook>, state: HomeState) {
    val putOff = looks.map { it.key }.filter { it in state.later }
    looks.forEach { state.markSeen(it.key, true) }
    state.markLater(putOff, false)
    state.say(
        "Done: " + (looks.singleOrNull()?.title ?: looks.size.toString()),
        undo = {
            looks.forEach { state.markSeen(it.key, false) }
            state.markLater(putOff, true)
        },
    )
}

/** Puts [term] off and, when it waited for a look, opens the next thing that does; or takes it back. */
fun toggleLater(term: HomeTerm, data: HomeData, state: HomeState) {
    val look = data.newLooks.firstOrNull { it.term?.key == term.key }
    if (setLater(listOf(term), state) && look != null) openNext(look, data.newLooks, data, state)
}

/** Puts [terms] off, or takes them back when all of them are: whether they were put off. */
fun setLater(terms: List<HomeTerm>, state: HomeState): Boolean {
    val isLater = terms.any { it.state != OtStateKind.Later }
    val keys = terms.map(::lookKey).filter { (it in state.later) != isLater }
    state.markLater(keys, isLater)
    state.say(
        (if (isLater) "Later: " else "Not for later: ") + (terms.singleOrNull()?.title ?: terms.size.toString()),
        undo = { state.markLater(keys, !isLater) },
    )
    return isLater
}

/** Opens what comes after [look] in [looks], from the top again after the last. */
private fun openNext(look: HomeLook, looks: List<HomeLook>, data: HomeData, state: HomeState) {
    val next = looks.dropWhile { it.key != look.key }.drop(1).firstOrNull() ?: looks.firstOrNull { it.key != look.key }
    val term = next?.term
    val group = term?.let { data.groupOf(it.key) }
    if (term != null && group != null) openTerm(state, group, term)
}

/** Marks the finished of [terms] as opened, once the owner is at the window that shows them. */
@Composable
private fun ReadWhileShown(terms: List<HomeTerm>, state: HomeState) {
    val isWindowFocused = LocalWindowInfo.current.isWindowFocused
    val finished = terms.filter { it.state == OtStateKind.Done && it.sessionId != null }.map(::lookKey)
    LaunchedEffect(finished, isWindowFocused) {
        if (isWindowFocused) finished.forEach(state::markRead)
    }
}

/** Otto's page: its own terminal, plain. */
@Composable
fun OttoPage(state: HomeState, terminals: TermHost, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        OtBar {
            OtBarTitle("Otto")
            Spacer(Modifier.weight(1f))
            StatsKey(state)
        }
        val session = terminals.session(OTTO_KEY, TermSpec.Otto)
        if (session != null) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(start = OtSpace.s8, top = OtSpace.s6)) {
                TerminalView(session, Modifier.fillMaxSize(), isFocused = state.editing == null)
            }
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BasicText("Otto's terminal could not start: is `otto` installed?", style = OtTheme.type.body.copy(color = OtTheme.colors.content05))
            }
        }
    }
}

private val BRANCH_MAX = 240.dp

/** Neither of two terminals side by side is dragged under this share of the page. */
private const val SPLIT_LEAST = 0.15f

/** What a terminal of Otto's own is kept by. */
const val OTTO_KEY = "otto"
