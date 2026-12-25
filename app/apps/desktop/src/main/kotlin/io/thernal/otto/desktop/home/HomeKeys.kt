package io.thernal.otto.desktop.home

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.composables.icons.lucide.Archive
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Columns2
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.MessageSquareText
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.PanelRight
import com.composables.icons.lucide.PanelTop
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Send
import com.composables.icons.lucide.SquareTerminal
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.X
import com.composables.icons.lucide.ZoomIn
import com.composables.icons.lucide.ZoomOut
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.desktop.desk.DeskChord
import io.thernal.otto.desktop.desk.DeskEntry
import io.thernal.otto.desktop.desk.DeskGroup
import io.thernal.otto.desktop.desk.DeskMenu
import io.thernal.otto.desktop.reply.Replies

/**
 * Everything a key does in the window now, as the menu bar and the tray show it too. The menu bar is drawn again only
 * when what it says changes ([entries]); a press runs what the entry does at that moment.
 */
@Stable
class HomeKeys {
    private var latest: List<DeskEntry> = emptyList()

    var entries by mutableStateOf<List<DeskEntry>>(emptyList())
        private set

    fun update(now: List<DeskEntry>) {
        latest = now
        if (now.map(::face) != entries.map(::face)) {
            entries = now.map { entry -> entry.on(run = { run(entry.id) }) }
        }
    }

    /** The entry that is on and whose chord [isPressed]. */
    fun pressed(isPressed: (DeskChord) -> Boolean): DeskEntry? {
        return latest.firstOrNull { entry -> entry.isEnabled && !entry.isSystemKey && entry.chord?.let(isPressed) == true }
    }

    private fun run(id: String) {
        latest.firstOrNull { entry -> entry.id == id && entry.isEnabled }?.run?.invoke()
    }

    private fun face(entry: DeskEntry): List<Any?> = listOf(entry.id, entry.label, entry.isEnabled, entry.chord)
}

/** The home's entries: what its buttons and rows do, each with its key. */
fun homeEntries(
    data: HomeData,
    state: HomeState,
    terminals: TermHost,
    replies: Replies? = null,
): List<DeskEntry> {
    val group = (state.page as? HomePage.Group)?.key?.let(data::group)
    val shown = group?.let { shownTab(it, state) }
    return fileEntries(group = group, shown = shown, state = state, terminals = terminals) +
        tabEntries(group = group, shown = shown, data = data, state = state) +
        replyEntries(group = group, shown = shown, state = state, replies = replies) +
        goEntries(data = data, state = state) +
        viewEntries(group = group, state = state)
}

private fun fileEntries(
    group: HomeGroup?,
    shown: HomeTerm?,
    state: HomeState,
    terminals: TermHost,
): List<DeskEntry> {
    val hidden = group?.hiddenTerms.orEmpty()
    return listOf(
        DeskEntry(
            id = "new-terminal",
            label = "New terminal",
            icon = Lucide.SquareTerminal,
            group = DeskGroup.Do,
            menu = DeskMenu.File,
            run = { group?.let(state::newShell) },
            chord = HomeChords.NewTerminal,
            isEnabled = group?.isHere == true,
        ),
        DeskEntry(
            id = "new-agent",
            label = "New agent…",
            icon = Lucide.Bot,
            group = DeskGroup.Do,
            menu = DeskMenu.File,
            run = { state.writeAgent(group) },
            chord = HomeChords.NewAgent,
        ),
        DeskEntry(
            id = "open-project",
            label = "Open a project…",
            icon = Lucide.FolderOpen,
            group = DeskGroup.Do,
            menu = DeskMenu.File,
            run = { state.menu = HomeMenu.OpenProject(state.projectKeyAt) },
            chord = HomeChords.OpenProject,
        ),
        DeskEntry(
            id = "close-tab",
            label = "Close terminal",
            icon = Lucide.X,
            group = DeskGroup.Do,
            menu = DeskMenu.File,
            run = {
                if (group != null && shown != null) {
                    requestClose(
                        terms = tabsToClose(key = shown.key, group = group, state = state),
                        groupKey = group.key,
                        state = state,
                        terminals = terminals,
                    )
                }
            },
            chord = HomeChords.CloseTab,
            isEnabled = shown != null,
            isDividedAbove = true,
        ),
        DeskEntry(
            id = "closed-tabs",
            label = "Show hidden terminals",
            icon = Lucide.PanelTop,
            group = DeskGroup.Do,
            menu = DeskMenu.File,
            run = { state.unhide(hidden.map { it.key }) },
            chord = HomeChords.ClosedTabs,
            isEnabled = hidden.isNotEmpty(),
        ),
    )
}

/** What is done to the terminal shown, and the way to its project's others. */
private fun tabEntries(
    group: HomeGroup?,
    shown: HomeTerm?,
    data: HomeData,
    state: HomeState,
): List<DeskEntry> {
    val look = shown?.let { term -> data.looks.firstOrNull { it.term?.key == term.key } }
    val terms = group?.terms.orEmpty()
    val step = { by: Int ->
        if (group != null && shown != null) {
            val next = (terms.indexOfFirst { it.key == shown.key } + by).mod(terms.size)
            state.showTerm(group = group.key, term = terms[next].key)
        }
    }
    val tabs = HomeChords.Tabs.zip(terms).mapIndexed { index, (chord, term) ->
        DeskEntry(
            id = "tab-${index + 1}",
            label = term.title,
            icon = Lucide.SquareTerminal,
            group = DeskGroup.GoTo,
            menu = null,
            run = { group?.let { state.showTerm(group = it.key, term = term.key) } },
            chord = chord,
        )
    }
    return listOf(
        DeskEntry(
            id = "done",
            label = "Done, open the next",
            icon = Lucide.CircleCheck,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { look?.let { doneLook(look = it, data = data, state = state) } },
            chord = HomeChords.Done,
            // On a reply's page its key sends the comment being written.
            isEnabled = look?.canBeDone == true && state.shownReply == null,
        ),
        DeskEntry(
            id = "later",
            label = if (shown?.state == OtStateKind.Later) {
                "Not for later"
            } else {
                "Later"
            },
            icon = OtStateKind.Later.icon,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { shown?.let { toggleLater(term = it, data = data, state = state) } },
            chord = HomeChords.Later,
            isEnabled = shown?.canWait == true,
        ),
        DeskEntry(
            id = "rename",
            label = "Rename terminal",
            icon = Lucide.Pencil,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = {
                if (group != null && shown != null) {
                    // The name is written in its row, which may be folded away.
                    state.reveal(group)
                    state.editing = HomeEdit(name = "t:" + shown.key)
                }
            },
            chord = HomeChords.Rename,
            isEnabled = shown != null,
        ),
        DeskEntry(
            id = "next-tab",
            label = "Next terminal",
            icon = Lucide.ArrowRight,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { step(1) },
            chord = HomeChords.NextTab,
            isEnabled = terms.size > 1,
        ),
        DeskEntry(
            id = "previous-tab",
            label = "Previous terminal",
            icon = Lucide.ArrowLeft,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { step(-1) },
            chord = HomeChords.PreviousTab,
            isEnabled = terms.size > 1,
        ),
    ) + tabs
}

/** The comments on the last reply of the terminal shown. */
private fun replyEntries(
    group: HomeGroup?,
    shown: HomeTerm?,
    state: HomeState,
    replies: Replies?,
): List<DeskEntry> {
    val isFor = shown != null && replies?.isFor(shown) == true
    val unsent = shown?.let { replies?.of(it) }?.unsent.orEmpty()
    return listOf(
        DeskEntry(
            id = "reply",
            label = if (state.shownReply == null) {
                "Comment on the reply"
            } else {
                "Back to the terminal"
            },
            icon = Lucide.MessageSquareText,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { if (group != null && shown != null) replies?.toggle(group.key, shown) },
            chord = HomeChords.Reply,
            isEnabled = isFor,
            isDividedAbove = true,
        ),
        DeskEntry(
            id = "send-comments",
            label = "Send the comments",
            icon = Lucide.Send,
            group = DeskGroup.Do,
            menu = DeskMenu.Actions,
            run = { shown?.let { replies?.sendAll(it) } },
            chord = HomeChords.SendComments,
            isEnabled = isFor && unsent.isNotEmpty(),
        ),
    )
}

private fun goEntries(
    data: HomeData,
    state: HomeState,
): List<DeskEntry> {
    val places = listOf(
        DeskEntry(
            id = "back",
            label = "Back",
            icon = Lucide.ChevronLeft,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { state.back(data::has) },
            chord = HomeChords.Back,
            isEnabled = state.canGoBack(data::has),
            isDividedAbove = true,
        ),
        DeskEntry(
            id = "forward",
            label = "Forward",
            icon = Lucide.ChevronRight,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { state.forward(data::has) },
            chord = HomeChords.Forward,
            isEnabled = state.canGoForward(data::has),
        ),
        DeskEntry(
            id = "go-otto",
            label = "Otto",
            icon = Lucide.MessageSquare,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { state.page = HomePage.Otto },
            chord = HomeChords.Otto,
            isDividedAbove = true,
        ),
        DeskEntry(
            id = "go-trees",
            label = "Worktrees",
            icon = Lucide.GitBranch,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { state.page = HomePage.Trees },
            chord = HomeChords.Trees,
        ),
        DeskEntry(
            id = "find",
            label = "Search the archive",
            icon = Lucide.Archive,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = state::askFind,
            chord = HomeChords.Find,
        ),
    )
    val rows = HomeChords.Rows.zip(rowsShown(data = data, state = state)).mapIndexed { index, (chord, row) ->
        DeskEntry(
            id = "row-${index + 1}",
            label = rowName(row = row, data = data),
            icon = Lucide.SquareTerminal,
            group = DeskGroup.GoTo,
            menu = DeskMenu.Go,
            run = { openRow(row = row, data = data, state = state) },
            chord = chord,
            isDividedAbove = index == 0,
        )
    }
    return places + rows
}

private fun viewEntries(
    group: HomeGroup?,
    state: HomeState,
): List<DeskEntry> {
    return listOf(
        DeskEntry(
            id = "side-by-side",
            label = "Side by side",
            icon = Lucide.Columns2,
            group = DeskGroup.View,
            menu = DeskMenu.View,
            run = { group?.let { toggleSplit(group = it, state = state) } },
            chord = HomeChords.SideBySide,
            isEnabled = (group?.terms?.size ?: 0) > 1,
        ),
        DeskEntry(
            id = "stats",
            label = if (state.isStatsShown) {
                "Hide computers and accounts"
            } else {
                "Show computers and accounts"
            },
            icon = Lucide.PanelRight,
            group = DeskGroup.View,
            menu = DeskMenu.View,
            run = state::toggleStats,
            chord = HomeChords.Stats,
        ),
        DeskEntry(
            id = "text-bigger",
            label = "Bigger text",
            icon = Lucide.ZoomIn,
            group = DeskGroup.View,
            menu = DeskMenu.View,
            run = { state.growText(1) },
            chord = HomeChords.TextBigger,
            isDividedAbove = true,
        ),
        DeskEntry(
            id = "text-smaller",
            label = "Smaller text",
            icon = Lucide.ZoomOut,
            group = DeskGroup.View,
            menu = DeskMenu.View,
            run = { state.growText(-1) },
            chord = HomeChords.TextSmaller,
        ),
        DeskEntry(
            id = "text-actual",
            label = "Actual size",
            icon = Lucide.Type,
            group = DeskGroup.View,
            menu = DeskMenu.View,
            run = state::resetText,
            chord = HomeChords.TextActual,
        ),
    )
}

/** What the application itself does, after the window's own: ⌘W closes a terminal, so the window takes Shift with it. */
fun windowEntries(
    onSettings: () -> Unit,
    onMinimise: () -> Unit,
    onClose: () -> Unit,
): List<DeskEntry> = listOf(
    DeskEntry(
        id = "go-settings",
        label = "Settings",
        icon = Lucide.Settings,
        group = DeskGroup.GoTo,
        menu = DeskMenu.Go,
        run = onSettings,
        chord = HomeChords.Settings,
        isSystemKey = true,
    ),
    DeskEntry(
        id = "minimise",
        label = "Minimise",
        icon = Lucide.Minus,
        group = DeskGroup.View,
        menu = DeskMenu.Window,
        run = onMinimise,
        chord = HomeChords.Minimise,
    ),
    DeskEntry(
        id = "close-window",
        label = "Close the window",
        icon = Lucide.X,
        group = DeskGroup.View,
        menu = DeskMenu.Window,
        run = onClose,
        chord = HomeChords.CloseWindow,
    ),
)
