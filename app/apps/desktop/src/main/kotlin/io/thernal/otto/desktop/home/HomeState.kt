package io.thernal.otto.desktop.home

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.util.prefs.Preferences

/** What the middle of the window shows. */
sealed interface HomePage {
    /** A project's terminal, the one of its rows chosen. */
    data class Group(val key: String) : HomePage

    /** A new agent being written ([HomeState.draft]). */
    data object NewAgent : HomePage

    data object Settings : HomePage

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

    data class Term(val key: String) : MenuTarget

    data class Look(val key: String) : MenuTarget
}

/** What floats over the window, at [at] in the window's pixels. */
sealed interface HomeMenu {
    val at: IntOffset

    /** The menu of [target]'s row in the column. */
    data class Row(override val at: IntOffset, val target: MenuTarget) : HomeMenu

    /** The choices of [part] for the agent being written. */
    data class Draft(override val at: IntOffset, val part: DraftPart) : HomeMenu

    data class OpenProject(override val at: IntOffset) : HomeMenu
}

/** The terminals the owner asked to close, at least one an agent: the window asks whether to archive them too. */
data class CloseAsk(val terms: List<HomeTerm>, val groupKey: String?)

/** A name being written where it stands, in its row: [name] as [HomeState.names] keeps it. */
data class HomeEdit(val name: String)

/** What is chosen for a new agent beside its task. */
enum class DraftPart {
    Project,
    Account,
    Place,
}

/**
 * The agent being written: its [task], and the project it opens in — [project] on [macId], in the folder [path].
 * [account] is `null` until the owner chooses
 * one, and [isInWorktree] while the daemon decides.
 */
data class AgentDraft(
    val task: String = "",
    val macId: String? = null,
    val project: String? = null,
    val path: String? = null,
    val account: String? = null,
    val isInWorktree: Boolean? = null,
    val isStarting: Boolean = false,
)

/** A word at the bottom of the window, with what Undo does. */
data class HomeToast(val text: String, val undo: (() -> Unit)? = null, val id: Long = System.nanoTime())

/**
 * The window's own state: the page, the chosen terminal of each project, what is folded, what floats. What the owner
 * arranged (the projects opened, folds, the right column, what they said done) is kept between runs.
 */
@Stable
class HomeState(private val prefs: Preferences = Preferences.userRoot().node("io/thernal/otto/home")) {
    private var shownPage by mutableStateOf<HomePage>(HomePage.Otto)

    /** The places shown before this one, the last at the end: the way [back]; and those gone back from, the way [forward]. */
    private val behind = mutableStateListOf<HomePlace>()
    private val ahead = mutableStateListOf<HomePlace>()

    var page: HomePage
        get() = shownPage
        set(next) = go(placeOf(next))

    private val place: HomePlace
        get() = placeOf(shownPage).copy(isReply = shownReply != null)

    /** The terminal whose last reply was opened in its place. */
    private var replyOf by mutableStateOf<String?>(null)

    /** The terminal whose last reply is shown now, instead of its screen. */
    val shownReply: String?
        get() = replyOf?.takeIf { key -> (shownPage as? HomePage.Group)?.let { tabOf[it.key] } == key }

    /** Whether Esc leaves the page: a terminal's Esc is its program's. */
    val isPageLeft: Boolean
        get() = when (shownPage) {
            HomePage.NewAgent, HomePage.Settings, HomePage.Trees, is HomePage.Look -> true
            HomePage.Otto -> false
            is HomePage.Group -> shownReply != null
        }

    /** The place shown before this one that [isThere] still, else Otto's page. */
    fun back(isThere: (HomePlace) -> Boolean = { true }) {
        if (!step(from = behind, to = ahead, isThere = isThere)) shownPage = HomePage.Otto
    }

    /** The place last gone back from that [isThere] still. */
    fun forward(isThere: (HomePlace) -> Boolean = { true }) {
        step(from = ahead, to = behind, isThere = isThere)
    }

    fun canGoBack(isThere: (HomePlace) -> Boolean): Boolean = behind.any { it != place && isThere(it) }

    fun canGoForward(isThere: (HomePlace) -> Boolean): Boolean = ahead.any { it != place && isThere(it) }

    /** Shows the terminal [term] of [group]. */
    fun showTerm(group: String, term: String) = go(HomePlace(HomePage.Group(group), term))

    /** Shows the last reply of the terminal [term] of [group] in its place. */
    fun showReply(group: String, term: String) {
        // The one at the right changes places with the one shown: a reply is read at the left.
        if (splitOf[group] == term) tabOf[group]?.let { splitOf[group] = it }
        go(HomePlace(HomePage.Group(group), term, isReply = true))
    }

    /** Shows the terminal again: the way back does not lead to the reply just left. */
    fun closeReply() {
        if (shownReply == null) return
        val terminal = place.copy(isReply = false)
        behind.remove(terminal)
        show(terminal)
    }

    private fun placeOf(page: HomePage) = HomePlace(page, (page as? HomePage.Group)?.let { tabOf[it.key] })

    private fun go(next: HomePlace) {
        val from = place
        if (next == from) return
        behind.remove(next)
        behind.add(from)
        while (behind.size > PAST_KEPT) behind.removeAt(0)
        ahead.clear()
        show(next)
    }

    private fun show(next: HomePlace) {
        if (next.page is HomePage.Group && next.term != null) tabOf[next.page.key] = next.term
        replyOf = next.term.takeIf { next.isReply }
        shownPage = next.page
    }

    /** Shows the last of [from], letting go of those that are there no more; whether there was one. */
    private fun step(
        from: MutableList<HomePlace>,
        to: MutableList<HomePlace>,
        isThere: (HomePlace) -> Boolean,
    ): Boolean {
        val here = place
        while (from.isNotEmpty()) {
            val next = from.removeAt(from.lastIndex)
            if (next == here || !isThere(next)) continue
            to.remove(here)
            to.add(here)
            show(next)
            return true
        }
        return false
    }

    val tabOf = mutableStateMapOf<String, String>()
    val splitOf = mutableStateMapOf<String, String>()
    val openProjects = mutableStateMapOf<String, Boolean>()
    val openSections = mutableStateMapOf<String, Boolean>()
    var isStatsShown by mutableStateOf(prefs.getBoolean("stats", true))
    var menu by mutableStateOf<HomeMenu?>(null)

    /** Where the pointer last pressed, in the window's pixels: a right-button menu opens there. */
    var pointer: IntOffset = IntOffset.Zero

    /** The agent being written: what was typed stays while the owner looks elsewhere. */
    var draft by mutableStateOf(AgentDraft())

    /** The agent just started, `macId/sessionId`: its terminal opens once the board has it. */
    var awaited by mutableStateOf<String?>(null)

    /** Where the Open a project key is: its menu opens under it, from the keyboard too. */
    var projectKeyAt: IntOffset = IntOffset.Zero

    var editing by mutableStateOf<HomeEdit?>(null)
    var toast by mutableStateOf<HomeToast?>(null)
    var find by mutableStateOf("")

    /** The archive's search was asked for from the keyboard and has not taken it yet. */
    var isFindAsked by mutableStateOf(false)
    val shells = mutableStateMapOf<String, List<HomeTerm>>()

    /** The projects of this computer the owner opened, each with its folder; they stay until closed. */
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

    /** The size of the terminals' text, in points; a file read here grows with it. */
    var textSize by mutableStateOf(prefs.getFloat("textSize", TEXT_SIZE).coerceIn(TEXT_LEAST, TEXT_MOST))
        private set

    /** The left terminal's share of a group's page when two stand side by side. */
    var splitShare by mutableStateOf(prefs.getFloat("splitShare", HALF))

    /** Each open section's share of the left column's height. */
    val sectionShares = mutableStateMapOf<String, Float>()

    /**
     * The owner's own names: `t:` a terminal's key, `p:` a project's. An agent's stays here only until
     * the daemon has it ([HomeController.handNames]): every app shows it from there.
     */
    val names = mutableStateMapOf<String, String>()

    /** The agents' tabs the owner closed without archiving: the agent runs on, its tab is gone until opened again. */
    var hidden by mutableStateOf(prefs.lines("hidden").toSet())
        private set

    /** Rows of the left column chosen together (`t:` a terminal, `l:` a look, `g:` a project), and where a Shift range starts. */
    var picked by mutableStateOf<List<String>>(emptyList())
    var pickFrom: String? = null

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
        prefs.get("projects", "").split('\n').filter { it.isNotBlank() }.forEach { openProjects[it.removePrefix("-")] = !it.startsWith('-') }
        prefs.get("shares", "").split(',').mapNotNull { pair ->
            pair.split('=').takeIf { it.size == 2 }?.let { (key, share) -> share.toFloatOrNull()?.let { key to it } }
        }.forEach { (key, share) -> sectionShares[key] = share }
        prefs.lines("opened").mapNotNull { line ->
            line.split('\t').takeIf { it.size == 2 }
        }.forEach { (project, path) -> opened[project] = path }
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

    /** Makes the text [steps] points bigger, or smaller when negative. */
    fun growText(steps: Int) = keepTextSize(textSize + steps)

    /** Gives the text the size it began with. */
    fun resetText() = keepTextSize(TEXT_SIZE)

    private fun keepTextSize(size: Float) {
        textSize = size.coerceIn(TEXT_LEAST, TEXT_MOST)
        prefs.putFloat("textSize", textSize)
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
        listOf(behind, ahead).forEach { places -> places.replaceAll { if (it.term == from) it.copy(term = to) else it } }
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

    /** Opens [project] of this computer in the column, a terminal of it in [path]. */
    fun openProject(project: String, path: String) {
        opened[project] = path
        prefs.putLines("opened", opened.entries.map { "${it.key}\t${it.value}" })
    }

    fun closeProject(project: String) {
        if (opened.remove(project) == null) return
        prefs.putLines("opened", opened.entries.map { "${it.key}\t${it.value}" })
    }

    /** Unfolds what [group]'s rows are under, so that the row of the terminal shown is in sight. */
    fun reveal(group: HomeGroup) {
        val keys = listOf(deviceFold(group.macId), group.key).filter { openProjects[it] != true }
        if (keys.isEmpty()) return
        keys.forEach { openProjects[it] = true }
        prefs.put("projects", foldLines())
    }

    /** Whether the project or computer [name] is unfolded: as the owner left it, else as [isActive]. */
    fun isProjectOpen(name: String, isActive: Boolean): Boolean = openProjects[name] ?: isActive

    fun toggleProject(name: String, isActive: Boolean) {
        openProjects[name] = !isProjectOpen(name, isActive)
        prefs.put("projects", foldLines())
    }

    /** A folded one is kept too, as `-key`: it must not unfold by itself for being active. */
    private fun foldLines(): String = openProjects.entries.joinToString("\n") { (key, isOpen) -> if (isOpen) key else "-$key" }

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

    /** Opens the page of a new agent, in [group] when it is asked for from there; what was typed before stays. */
    fun writeAgent(group: HomeGroup? = null) {
        menu = null
        if (group != null) {
            val isSame = draft.project == group.project && draft.macId == group.macId
            val path = group.terms.firstOrNull { it.key == tabOf[group.key] }?.folder ?: group.path
            draft = draft.copy(macId = group.macId, project = group.project, path = path, account = draft.account.takeIf { isSame })
        }
        page = HomePage.NewAgent
    }

    /** A new shell in [group], in the folder of the terminal shown there, chosen. */
    fun newShell(group: HomeGroup): HomeTerm {
        shellCount++
        val term = HomeTerm(
            key = "shell:$shellCount",
            title = System.getenv("SHELL")?.substringAfterLast('/') ?: "zsh",
            state = io.thernal.otto.core.designsystem.components.ot.OtStateKind.Idle,
            now = "",
            kind = TermKind.Shell,
            cwd = group.terms.firstOrNull { it.key == tabOf[group.key] }?.folder ?: group.path,
        )
        shells[group.key] = shells[group.key].orEmpty() + term
        showTerm(group = group.key, term = term.key)
        reveal(group)
        return term
    }

    /** A shell running [command] in [folder], in the project [groupKey], chosen. */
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
        showTerm(group = groupKey, term = term.key)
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

    companion object {
        /** The design's own size of a terminal's text. */
        const val TEXT_SIZE = 12.5f
        private const val TEXT_LEAST = 8.5f
        private const val TEXT_MOST = 28.5f

        // Only the latest marks are kept: an old one names a finish no agent has any more.
        private const val MARKS_KEPT = 400
        private const val PAST_KEPT = 20
        private const val DOUBLE_CLICK_MS = 400L
        private const val SIDE_WIDTH = 256f
        private const val STATS_WIDTH = 288f
        private const val HALF = 0.5f
    }
}

/** What a computer's fold is kept by. */
fun deviceFold(macId: String?): String = "m:" + (macId ?: HERE)
