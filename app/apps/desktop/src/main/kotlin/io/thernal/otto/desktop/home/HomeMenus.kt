package io.thernal.otto.desktop.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import com.composables.icons.lucide.Archive
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.BookmarkX
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.FolderPlus
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PanelTop
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Wand
import com.composables.icons.lucide.X
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.designsystem.components.ot.OtField
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.components.ot.OtMenuEmpty
import io.thernal.otto.core.designsystem.components.ot.OtMenuItem
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import javax.swing.JFileChooser

/** What floats over the window now: a row's menu, a choice for the agent being written, the project key's. */
@Composable
fun HomeMenus(data: HomeData, state: HomeState, controller: HomeController, terminals: TermHost, nowMs: Long) {
    val menu = state.menu ?: return
    val dismiss = { state.menu = null }
    when (menu) {
        is HomeMenu.Row -> OtMenu(menu.at, dismiss) { RowItems(menu.target, data, state, controller, terminals) }
        is HomeMenu.Draft -> OtMenu(menu.at, dismiss, isWide = true) { DraftItems(menu.part, data, state, controller, nowMs) }
        is HomeMenu.OpenProject -> OtMenu(menu.at, dismiss, isWide = true) {
            ProjectItems(data, controller, nowMs) { project, path ->
                state.menu = null
                state.openProject(project, path)
                state.page = HomePage.Group(groupKey(data.hereMacId, project))
            }
        }
    }
}

/** Writes another name for [name] (`t:`, `p:`) where it stands, in its row; or gives its own back. */
@Composable
private fun NameItems(name: String, state: HomeState, isNamed: Boolean = name in state.names) {
    OtMenuItem("Rename", onClick = { state.menu = null; state.editing = HomeEdit(name) }, icon = Lucide.Pencil)
    if (isNamed) {
        OtMenuItem("Its own name", onClick = { state.menu = null; state.rename(name, "") }, icon = Lucide.RotateCcw)
    }
}

/** Moves [term]'s work to another account of its computer, one press each; the end is what is used of its five hours. */
@Composable
private fun MoveItems(term: HomeTerm, data: HomeData, state: HomeState, controller: HomeController) {
    data.otherAccounts(term).forEachIndexed { index, account ->
        OtMenuItem(
            "Move to ${account.name}",
            onClick = {
                state.menu = null
                controller.moveAgent(term, account.name)
            },
            icon = Lucide.ArrowRight,
            end = account.fiveHours?.let { "$it%" },
            isHot = maxOf(account.fiveHours ?: 0, account.week ?: 0) >= HOT,
            isSeparated = index == 0,
            tooltip = "A new chat goes on from a handover, this one is archived",
        )
    }
}

/** Puts [terms] off, or takes them back when they all are. */
@Composable
private fun LaterItem(terms: List<HomeTerm>, state: HomeState, end: String? = null) {
    val waiting = terms.filter { it.canWait }
    if (waiting.isEmpty()) return
    val isLater = waiting.all { it.state == OtStateKind.Later }
    OtMenuItem(
        if (isLater) "Not for later" else "Later",
        onClick = {
            state.menu = null
            state.picked = emptyList()
            setLater(waiting, state)
        },
        icon = if (isLater) Lucide.BookmarkX else OtStateKind.Later.icon,
        end = end,
        tooltip = if (isLater) null else "Waits behind the rest until you say done",
    )
}

@Composable
private fun RowItems(target: MenuTarget, data: HomeData, state: HomeState, controller: HomeController, terminals: TermHost) {
    val rowKey = when (target) {
        is MenuTarget.Group -> "g:" + target.key
        is MenuTarget.Term -> "t:" + target.key
        is MenuTarget.Look -> "l:" + target.key
    }
    if (rowKey != null && rowKey in state.picked && state.picked.size > 1) {
        PickedItems(data, state, controller, terminals)
        return
    }
    when (target) {
        is MenuTarget.Group -> {
            val group = data.group(target.key) ?: return
            if (group.isHere) OtMenuItem("New terminal", onClick = { state.menu = null; state.newShell(group) }, icon = Lucide.Plus)
            OtMenuItem("New agent", onClick = { state.writeAgent(group) }, icon = Lucide.Bot)
            NameItems("p:" + group.project, state)
            if (group.hiddenTerms.isNotEmpty()) {
                OtMenuItem(
                    "Show hidden",
                    onClick = { state.menu = null; state.unhide(group.hiddenTerms.map { it.key }) },
                    icon = Lucide.PanelTop,
                    end = group.hiddenTerms.size.toString(),
                )
            }
            if (group.terms.isNotEmpty()) {
                OtMenuItem(
                    "Hide its terminals",
                    onClick = { closeGroups(listOf(group), state, terminals) },
                    icon = Lucide.X,
                    isSeparated = true,
                    tooltip = "Its agents keep running",
                )
            } else if (group.isHere && group.project in state.opened) {
                OtMenuItem("Close project", onClick = { closeGroups(listOf(group), state, terminals) }, icon = Lucide.X, isSeparated = true)
            }
            OtMenuItem(
                "Archive",
                onClick = { archiveAll(group.terms + group.hiddenTerms, state, terminals, controller, group) },
                icon = Lucide.Archive,
                isSeparated = group.terms.isEmpty(),
                tooltip = "Ends its agents, keeps them in the archive",
            )
        }
        is MenuTarget.Term -> {
            val term = data.term(target.key) ?: return
            val group = data.groupOf(term.key)
            LaterItem(listOf(term), state)
            NameItems(
                "t:" + term.key,
                state,
                isNamed = term.tabName != null || "t:" + term.key in state.names,
            )
            if (term.kind == TermKind.Shell) {
                OtMenuItem("Close", onClick = { requestClose(listOf(term), group?.key, state, terminals) }, icon = Lucide.X, isSeparated = true)
            } else {
                term.branch?.let { branch ->
                    OtMenuItem("Copy branch", onClick = { copy(branch, state) }, icon = Lucide.GitBranch)
                }
                MoveItems(term, data, state, controller)
                OtMenuItem(
                    "Hide",
                    onClick = { hideTabs(listOf(term), state, terminals) },
                    icon = Lucide.X,
                    isSeparated = true,
                    tooltip = "The agent keeps running",
                )
                OtMenuItem(
                    "Archive",
                    onClick = { archiveTerms(listOf(term), state, terminals, controller) },
                    icon = Lucide.Archive,
                    tooltip = "Ends the agent, keeps it in the archive",
                )
            }
        }
        is MenuTarget.Look -> {
            val look = data.looks.firstOrNull { it.key == target.key } ?: return
            if (look.canBeDone) OtMenuItem("Done", onClick = { state.menu = null; doneLook(look, data, state) }, icon = Lucide.CircleCheck)
            OtMenuItem(
                "Open",
                onClick = {
                    state.menu = null
                    val term = look.term
                    val group = term?.let { data.groupOf(it.key) }
                    if (term != null && group != null) openTerm(state, group, term) else state.page = HomePage.Look(look.key)
                },
                icon = Lucide.ExternalLink,
            )
            look.term?.let { term ->
                LaterItem(listOf(term), state)
                NameItems("t:" + term.key, state, isNamed = term.tabName != null || "t:" + term.key in state.names)
            }
            val copy = look.url ?: look.path ?: look.term?.cwd
            if (copy != null) {
                OtMenuItem(if (look.url != null) "Copy link" else "Copy path", onClick = { copy(copy, state) }, icon = Lucide.Copy)
            }
        }
    }
}

/** The menu of the rows picked together: Done for what waits for a look, close or archive for the tabs and groups. */
@Composable
private fun PickedItems(data: HomeData, state: HomeState, controller: HomeController, terminals: TermHost) {
    val looks = state.picked.filter { it.startsWith("l:") }.mapNotNull { key -> data.looks.firstOrNull { "l:" + it.key == key } }
    val finished = looks.filter { it.canBeDone }
    val groups = state.picked.filter { it.startsWith("g:") }.mapNotNull { data.group(it.removePrefix("g:")) }
    val terms = (
        state.picked.filter { it.startsWith("t:") }.mapNotNull { data.term(it.removePrefix("t:")) } +
            looks.mapNotNull { it.term } + groups.flatMap { it.terms }
        ).distinctBy { it.key }
    val clear = { state.picked = emptyList() }
    if (finished.isNotEmpty()) {
        OtMenuItem(
            "Done",
            onClick = {
                state.menu = null
                clear()
                sayDone(finished, state)
            },
            icon = Lucide.CircleCheck,
            end = finished.size.toString(),
        )
    }
    LaterItem(terms, state, end = terms.count { it.canWait }.toString())
    val agents = terms.filter { it.kind != TermKind.Shell }
    if (terms.isNotEmpty()) {
        OtMenuItem(
            "Hide",
            onClick = {
                clear()
                terms.filter { it.kind == TermKind.Shell }.forEach { shell ->
                    terminals.close(shell.key)
                    state.dropShell(shell.key)
                }
                if (agents.isNotEmpty()) hideTabs(agents, state, terminals) else state.menu = null
            },
            icon = Lucide.X,
            end = terms.size.toString(),
            isSeparated = looks.isNotEmpty(),
            tooltip = "The agents keep running",
        )
        OtMenuItem(
            "Archive",
            onClick = {
                clear()
                archiveTerms(terms, state, terminals, controller)
                state.say("${terms.size} in the archive")
            },
            icon = Lucide.Archive,
            end = terms.size.toString(),
            tooltip = "Ends the agents, keeps them in the archive",
        )
    }
}

/** Closes [groups]: their shells end, their agents run on out of sight. */
private fun closeGroups(groups: List<HomeGroup>, state: HomeState, terminals: TermHost) {
    val terms = groups.flatMap { it.terms }
    val (shells, agents) = terms.partition { it.kind == TermKind.Shell }
    shells.forEach { shell ->
        terminals.close(shell.key)
        state.dropShell(shell.key)
    }
    groups.filter { it.isHere }.forEach { state.closeProject(it.project) }
    if (agents.isNotEmpty()) hideTabs(agents, state, terminals) else state.menu = null
    if ((state.page as? HomePage.Group)?.key in groups.map { it.key }) state.page = HomePage.Otto
}

private fun copy(text: String, state: HomeState) {
    state.menu = null
    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    state.say("Copied")
}

/** Ends every terminal of [terms]; the agents go to the archive, the project [group] leaves the column. */
private fun archiveAll(terms: List<HomeTerm>, state: HomeState, terminals: TermHost, controller: HomeController, group: HomeGroup) {
    archiveTerms(terms, state, terminals, controller)
    if (group.isHere) state.closeProject(group.project)
    if (state.page == HomePage.Group(group.key)) state.page = HomePage.Otto
    state.say("${group.name} is in the archive")
}

/** What [part] of the agent being written can be. */
@Composable
private fun DraftItems(part: DraftPart, data: HomeData, state: HomeState, controller: HomeController, nowMs: Long) {
    val draft = state.draft
    val choose = { next: AgentDraft ->
        state.menu = null
        state.draft = next
    }
    when (part) {
        DraftPart.Project -> ProjectItems(data, controller, nowMs, others = data.groups.filter { !it.isHere }, onOther = { group ->
            choose(draft.copy(macId = group.macId, project = group.project, path = group.path, account = null))
        }) { project, path -> choose(draft.copy(macId = data.hereMacId, project = project, path = path, account = null)) }
        DraftPart.Account -> accountsFor(draft, data).forEach { account ->
            OtMenuItem(
                account.name,
                onClick = { choose(draft.copy(account = account.name)) },
                meta = account.maker,
                end = account.fiveHours?.let { "$it%" },
                isHot = maxOf(account.fiveHours ?: 0, account.week ?: 0) >= HOT,
                isCurrent = account == chosenAccount(draft, data),
            )
        }
        DraftPart.Place -> {
            OtMenuItem(
                "Automatic",
                onClick = { choose(draft.copy(isInWorktree = null)) },
                icon = Lucide.Wand,
                isCurrent = draft.isInWorktree == null,
                tooltip = "The checkout, or a new worktree when an agent works there already",
            )
            OtMenuItem("In a new worktree", onClick = { choose(draft.copy(isInWorktree = true)) }, icon = Lucide.GitBranch, isCurrent = draft.isInWorktree == true)
            OtMenuItem("In the checkout", onClick = { choose(draft.copy(isInWorktree = false)) }, icon = Lucide.Folder, isCurrent = draft.isInWorktree == false)
        }
    }
}

/** The accounts [draft] can run on: those of its computer. */
fun accountsFor(draft: AgentDraft, data: HomeData): List<HomeAccount> =
    data.accountsOn[draft.macId ?: data.hereMacId]?.ifEmpty { null } ?: data.accounts

/** The account [draft] runs on: the one chosen, else the first with room left, else the daemon's own choice. */
fun chosenAccount(draft: AgentDraft, data: HomeData): HomeAccount? {
    val accounts = accountsFor(draft, data)
    return accounts.firstOrNull { it.name == draft.account } ?: accounts.firstOrNull { maxOf(it.fiveHours ?: 0, it.week ?: 0) < HOT }
}

/**
 * The projects of this computer, found by [words]; [others], open on other computers, after them; and a folder of the
 * owner's own, an empty one too: a project is a folder.
 */
@Composable
private fun ProjectItems(
    data: HomeData,
    controller: HomeController,
    nowMs: Long,
    others: List<HomeGroup> = emptyList(),
    onOther: (HomeGroup) -> Unit = {},
    onPick: (project: String, path: String) -> Unit,
) {
    var words by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val lastAt = data.closed.groupBy { it.where }.mapValues { (_, c) -> c.maxOf { it.closedAt } }
    val isFound = { text: String -> words.trim().split(' ').all { w -> text.contains(w, ignoreCase = true) } }
    val repos = controller.hubs
        .filter { repo -> isFound("${repo.hub} ${repo.name} ${repo.path}") }
        .sortedByDescending { repo -> lastAt[whereOf(repo)] ?: 0L }
        .take(SHOWN)
    OtField(
        value = words,
        onValue = { words = it },
        placeholder = "Find a project",
        icon = Lucide.Search,
        focusRequester = focus,
        onEnter = { repos.firstOrNull()?.let { repo -> onPick(repo.hub, repo.path) } },
        modifier = Modifier.fillMaxWidth().padding(bottom = OtSpace.s4),
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
    if (repos.isEmpty() && controller.hubs.isNotEmpty()) OtMenuEmpty("Nothing found")
    repos.forEachIndexed { index, repo ->
        OtMenuItem(
            repo.hub,
            onClick = { onPick(repo.hub, repo.path) },
            meta = repoPart(repo.name, repo.path).takeIf { it != repo.hub },
            end = lastAt[whereOf(repo)]?.let { agoOf(it, nowMs) },
            isCurrent = index == 0,
        )
    }
    others.filter { isFound("${it.name} ${it.path}") }.forEachIndexed { index, group ->
        OtMenuItem(group.name, onClick = { onOther(group) }, meta = data.devices.firstOrNull { it.id == group.macId }?.name, isSeparated = index == 0)
    }
    OtMenuItem(
        "Another folder…",
        onClick = { chooseFolder()?.let { folder -> controller.projectOf(folder).let { (project, path) -> onPick(project, path) } } },
        icon = Lucide.FolderPlus,
        isSeparated = true,
        tooltip = "Any folder, or a new one: it becomes a project here",
    )
}

/** Where [repo] is, as the archive writes it. */
private fun whereOf(repo: HubRepo): String = "${repo.hub} ${repoPart(repo.name, repo.path)}"

/** The system's folder dialog, which can make a new folder; `null` when the owner turned back. */
private fun chooseFolder(): File? {
    if (HostOs.current != HostOs.MacOs) {
        val chooser = JFileChooser().apply { fileSelectionMode = JFileChooser.DIRECTORIES_ONLY }
        return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
    }
    // AWT's dialog is macOS's own; this property makes it choose folders.
    System.setProperty(MAC_FOLDERS, "true")
    return try {
        val dialog = FileDialog(null as Frame?, "Choose a folder", FileDialog.LOAD).apply { isVisible = true }
        dialog.file?.let { File(dialog.directory, it) }
    } finally {
        System.setProperty(MAC_FOLDERS, "false")
    }
}

private const val MAC_FOLDERS = "apple.awt.fileDialogForDirectories"
private const val HOT = 85
private const val SHOWN = 12
