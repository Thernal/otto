package io.thernal.otto.desktop.home

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.util.prefs.Preferences

/** What the middle of the window shows. */
sealed interface HomePage {
    /** A group's terminals as tabs. */
    data class Group(val key: String) : HomePage

    /** Otto's own terminal. */
    data object Otto : HomePage

    /** Something that waits for a look. */
    data class Look(val key: String) : HomePage

    /** The worktrees and what can be cleaned. */
    data object Trees : HomePage
}

/** What a row's menu is about. */
sealed interface MenuTarget {
    data class Group(val key: String) : MenuTarget

    data class Project(val name: String) : MenuTarget

    data class Term(val key: String) : MenuTarget

    data class Look(val key: String) : MenuTarget
}

/** What floats over the window, at [at] in the window's pixels. */
sealed interface HomeMenu {
    val at: IntOffset

    /** The menu of [target]'s row in the column, or of its tab. */
    data class Row(override val at: IntOffset, val target: MenuTarget, val isTab: Boolean = false) : HomeMenu

    data class NewAgent(override val at: IntOffset, val groupKey: String) : HomeMenu

    data class OpenProject(override val at: IntOffset) : HomeMenu
}

/** The terminals the owner asked to close, at least one an agent: the window asks whether to archive them too. */
data class CloseAsk(val terms: List<HomeTerm>, val groupKey: String?)

/** A name being written where it stands: [name] as [HomeState.names] keeps it, in its tab or in its row of the column. */
data class HomeEdit(val name: String, val isTab: Boolean = false)

/** A word at the bottom of the window, with what Undo does. */
data class HomeToast(val text: String, val undo: (() -> Unit)? = null, val id: Long = System.nanoTime())

/**
 * The window's own state: the page, the chosen tab of each group, what is folded, what floats. What the owner arranged
 * (folds, the right column, what they said done) is kept between runs.
 */
@Stable
class HomeState(private val prefs: Preferences = Preferences.userRoot().node("io/thernal/otto/home")) {
    var page by mutableStateOf<HomePage>(HomePage.Otto)
    val tabOf = mutableStateMapOf<String, String>()
    val splitOf = mutableStateMapOf<String, String>()
    val openProjects = mutableStateMapOf<String, Boolean>()
    val openSections = mutableStateMapOf<String, Boolean>()
    var isStatsShown by mutableStateOf(prefs.getBoolean("stats", true))
    var menu by mutableStateOf<HomeMenu?>(null)

    /** Where the pointer last pressed, in the window's pixels: a right-button menu opens there. */
    var pointer: IntOffset = IntOffset.Zero

    /** Where the New agent key and the Open a project key are: their menus open under them, from the keyboard too. */
    var agentKeyAt: IntOffset = IntOffset.Zero
    var projectKeyAt: IntOffset = IntOffset.Zero

    var editing by mutableStateOf<HomeEdit?>(null)
    var toast by mutableStateOf<HomeToast?>(null)
    var find by mutableStateOf("")

    /** The archive's search was asked for from the keyboard and has not taken it yet. */
    var isFindAsked by mutableStateOf(false)
    val shells = mutableStateMapOf<String, List<HomeTerm>>()
    val opened = mutableStateMapOf<String, String>()
    var seen by mutableStateOf(prefs.lines("seen").toSet())
        private set

    /** What finished and was opened since, and what the owner put off: by [lookKey], as [seen]. */
    var read by mutableStateOf(prefs.lines("read").toSet())
        private set
    var later by mutableStateOf(prefs.lines("later").toSet())
        private set
    private var shellCount = 0

    /** The left column's and the right column's widths, as the owner dragged them. */
    var sideWidth by mutableStateOf(prefs.getFloat("sideWidth", SIDE_WIDTH).dp)
    var statsWidth by mutableStateOf(prefs.getFloat("statsWidth", STATS_WIDTH).dp)

    /** The left terminal's share of a group's page when two stand side by side. */
    var splitShare by mutableStateOf(prefs.getFloat("splitShare", HALF))

    /** Each open section's share of the left column's height. */
    val sectionShares = mutableStateMapOf<String, Float>()

    /**
     * The owner's own names: `t:` a terminal's key, `g:` a group's, `p:` a project's. An agent's stays here only until
     * the daemon has it ([HomeController.handNames]): every app shows it from there.
     */
    val names = mutableStateMapOf<String, String>()

    /** The agents' tabs the owner closed without archiving: the agent runs on, its tab is gone until opened again. */
    var hidden by mutableStateOf(prefs.lines("hidden").toSet())
        private set

    /** Rows of the left column chosen together (`t:` a terminal, `l:` a look, `g:` a group), and where a Shift range starts. */
    var picked by mutableStateOf<List<String>>(emptyList())
    var pickFrom: String? = null

    /** Tabs of the group shown chosen together. */
    var pickedTabs by mutableStateOf<Set<String>>(emptySet())

    /** Whether Shift or Command was held when the pointer last pressed. */
    var isShiftPress = false
    var isCommandPress = false

    /** The row or tab clicked last and when: a second click on it soon after is a double click. */
    private var lastClick: Pair<String, Long>? = null

    var closeAsk by mutableStateOf<CloseAsk?>(null)

    /** A menu, the close dialog or a name being written has the keyboard: the window's shortcuts wait. */
    val isBusyWithKeys: Boolean
        get() = closeAsk != null || menu != null || editing != null

    init {
        prefs.get("sections", "waiting,projects").split(',').filter { it.isNotBlank() }.forEach { openSections[it] = true }
        prefs.get("projects", "").split('\n').filter { it.isNotBlank() }.forEach { openProjects[it] = true }
        prefs.get("shares", "").split(',').mapNotNull { pair ->
            pair.split('=').takeIf { it.size == 2 }?.let { (key, share) -> share.toFloatOrNull()?.let { key to it } }
        }.forEach { (key, share) -> sectionShares[key] = share }
        prefs.lines("names").mapNotNull { line ->
            line.split('\t').takeIf { it.size == 2 }
        }.forEach { (key, name) -> names[key] = name }
    }

    fun saveSizes() {
        prefs.putFloat("sideWidth", sideWidth.value)
        prefs.putFloat("statsWidth", statsWidth.value)
        prefs.putFloat("splitShare", splitShare)
        prefs.put("shares", sectionShares.entries.joinToString(",") { "${it.key}=${it.value}" })
    }

    /** Names [key] [name]; a blank name gives it back its own. */
    fun rename(key: String, name: String) {
        if (name.isBlank()) onOwnName(key)
        keepName(key, name)
    }

    /** Asked to give the thing its own name back: an agent's tab may have been named elsewhere. */
    var onOwnName: (String) -> Unit = {}

    /** [name] as this window keeps it for [key]; a blank one is let go. */
    fun keepName(key: String, name: String) {
        if (name.isBlank()) names.remove(key) else names[key] = name.trim()
        prefs.putLines("names", names.entries.map { "${it.key}\t${it.value}" })
    }

    fun hide(keys: Collection<String>) {
        hidden = hidden + keys
        prefs.putLines("hidden", hidden)
    }

    fun unhide(keys: Collection<String>) {
        if (keys.none { it in hidden }) return
        hidden = hidden - keys.toSet()
        prefs.putLines("hidden", hidden)
    }

    /** The work of the terminal [from] goes on in [to]: its tab stays in front, under the name the owner gave it. */
    fun follow(from: String, to: String) {
        tabOf.filterValues { it == from }.keys.forEach { tabOf[it] = to }
        names["t:$from"]?.let { name ->
            keepName("t:$to", name)
            keepName("t:$from", "")
        }
    }

    /** Forgets the closed tabs of agents no computer runs any more. */
    fun keepHidden(live: Set<String>) {
        if (hidden.all { it in live }) return
        hidden = hidden.filter { it in live }.toSet()
        prefs.putLines("hidden", hidden)
    }

    /**
     * A row's click: with Command it joins or leaves the rows picked, with Shift the rows from the last one picked to it
     * in [order] are picked; a plain click lets the picked go and [open]s the row, a second one soon after does
     * [onAgain] (a row's name is written there). The first click opens at once: it does not wait for a second.
     */
    fun pick(key: String, order: List<String>, onAgain: () -> Unit = {}, open: () -> Unit) {
        val from = pickFrom
        when {
            isCommandPress -> {
                picked = if (key in picked) picked - key else picked + key
                pickFrom = key
            }
            isShiftPress && from != null && from in order && key in order -> {
                val (a, b) = order.indexOf(from) to order.indexOf(key)
                picked = order.subList(minOf(a, b), maxOf(a, b) + 1)
            }
            else -> {
                picked = emptyList()
                pickFrom = key
                if (isAgain(key)) onAgain() else open()
            }
        }
    }

    /** A tab's click: as [pick], for the tabs of the group shown. */
    fun pickTab(key: String, order: List<String>, onAgain: () -> Unit = {}, open: () -> Unit) {
        val from = pickFrom
        when {
            isCommandPress -> {
                pickedTabs = if (key in pickedTabs) pickedTabs - key else pickedTabs + key
                pickFrom = key
            }
            isShiftPress && from != null && from in order && key in order -> {
                val (a, b) = order.indexOf(from) to order.indexOf(key)
                pickedTabs = order.subList(minOf(a, b), maxOf(a, b) + 1).toSet()
            }
            else -> {
                pickedTabs = emptySet()
                pickFrom = key
                if (isAgain(key)) onAgain() else open()
            }
        }
    }

    private fun isAgain(key: String): Boolean {
        val now = System.currentTimeMillis()
        val last = lastClick
        val isAgain = last != null && last.first == key && now - last.second < DOUBLE_CLICK_MS
        lastClick = if (isAgain) null else key to now
        return isAgain
    }

    /** Opens the archive's section with the keyboard in its search. */
    fun askFind() {
        if (!isOpen(SECTION_ARCHIVE)) toggle(SECTION_ARCHIVE)
        isFindAsked = true
    }

    fun isOpen(section: String): Boolean = openSections[section] == true

    fun toggle(section: String) {
        openSections[section] = !isOpen(section)
        prefs.put("sections", openSections.filterValues { it }.keys.joinToString(","))
    }

    fun isProjectOpen(name: String, isActive: Boolean): Boolean = openProjects[name] ?: isActive

    fun toggleProject(name: String, isActive: Boolean) {
        openProjects[name] = !isProjectOpen(name, isActive)
        prefs.put("projects", openProjects.filterValues { it }.keys.joinToString("\n"))
    }

    fun toggleStats() {
        isStatsShown = !isStatsShown
        prefs.putBoolean("stats", isStatsShown)
    }

    fun markSeen(key: String, isSeen: Boolean) {
        seen = if (isSeen) seen + key else seen - key
        prefs.putLines("seen", seen.toList().takeLast(MARKS_KEPT))
    }

    /** What [key] marks was opened: a chat the owner put off comes before it in its group's row. */
    fun markRead(key: String) {
        if (key in read) return
        read = read + key
        prefs.putLines("read", read.toList().takeLast(MARKS_KEPT))
    }

    /** Puts [keys] off, to wait behind the rest, or takes them back. */
    fun markLater(keys: Collection<String>, isLater: Boolean) {
        later = if (isLater) later + keys else later - keys.toSet()
        prefs.putLines("later", later.toList().takeLast(MARKS_KEPT))
    }

    /** A new shell in [group]'s folder, chosen. */
    fun newShell(group: HomeGroup): HomeTerm {
        shellCount++
        val term = HomeTerm(
            key = "shell:$shellCount",
            title = System.getenv("SHELL")?.substringAfterLast('/') ?: "zsh",
            state = io.thernal.otto.core.designsystem.components.ot.OtStateKind.Idle,
            now = "",
            kind = TermKind.Shell,
            cwd = group.path,
            branch = group.branch,
        )
        shells[group.key] = shells[group.key].orEmpty() + term
        tabOf[group.key] = term.key
        page = HomePage.Group(group.key)
        return term
    }

    /** A shell running [command] in [folder], in the group [groupKey], chosen. */
    fun newRun(groupKey: String, title: String, folder: String, command: String): HomeTerm {
        shellCount++
        val term = HomeTerm(
            key = "shell:$shellCount",
            title = title,
            state = io.thernal.otto.core.designsystem.components.ot.OtStateKind.Idle,
            now = command,
            kind = TermKind.Shell,
            cwd = folder,
        )
        shells[groupKey] = shells[groupKey].orEmpty() + term
        tabOf[groupKey] = term.key
        page = HomePage.Group(groupKey)
        return term
    }

    fun dropShell(key: String) {
        shells.keys.toList().forEach { group ->
            val left = shells[group].orEmpty().filterNot { it.key == key }
            if (left.isEmpty()) shells.remove(group) else shells[group] = left
        }
    }

    fun say(text: String, undo: (() -> Unit)? = null) {
        toast = HomeToast(text, undo)
    }

    private companion object {
        // Only the latest marks are kept: an old one names a finish no agent has any more.
        const val MARKS_KEPT = 400
        const val DOUBLE_CLICK_MS = 400L
        const val SIDE_WIDTH = 256f
        const val STATS_WIDTH = 288f
        const val HALF = 0.5f
    }
}
