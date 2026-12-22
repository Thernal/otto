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
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PanelTop
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.ot.OtField
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.components.ot.OtMenuEmpty
import io.thernal.otto.core.designsystem.components.ot.OtMenuItem
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

/** What floats over the window now: a row's menu, the new agent's, the project key's, a new name's field. */
@Composable
fun HomeMenus(data: HomeData, state: HomeState, controller: HomeController, terminals: TermHost, nowMs: Long) {
    val menu = state.menu ?: return
    val dismiss = { state.menu = null }
    when (menu) {
        is HomeMenu.Row -> OtMenu(menu.at, dismiss) { RowItems(menu.target, data, state, controller, terminals) }
        is HomeMenu.NewAgent -> {
            val group = data.group(menu.groupKey) ?: return dismiss()
            OtMenu(menu.at, dismiss, isWide = true) { NewAgentItems(group, data, state, controller) }
        }
        is HomeMenu.OpenProject -> OtMenu(menu.at, dismiss, isWide = true) { OpenProjectItems(data, state, controller, nowMs) }
    }
}

/** Writes another name for [name] (`t:`, `g:`, `p:`) where it stands, in its row or in its tab; or gives its own back. */
@Composable
private fun NameItems(name: String, state: HomeState, isTab: Boolean = false, isNamed: Boolean = name in state.names) {
    OtMenuItem("Rename", onClick = { state.menu = null; state.editing = HomeEdit(name, isTab) }, icon = Lucide.Pencil)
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
    val at = state.menu?.at ?: return
    val rowKey = when (target) {
        is MenuTarget.Group -> "g:" + target.key
        is MenuTarget.Term -> "t:" + target.key
        is MenuTarget.Look -> "l:" + target.key
        is MenuTarget.Project -> null
    }
    if (rowKey != null && rowKey in state.picked && state.picked.size > 1) {
        PickedItems(data, state, controller, terminals)
        return
    }
    when (target) {
        is MenuTarget.Group -> {
            val group = data.group(target.key) ?: return
            OtMenuItem("New terminal", onClick = { state.menu = null; state.newShell(group) }, icon = Lucide.Plus)
            OtMenuItem("New agent", onClick = { state.menu = HomeMenu.NewAgent(at, group.key) }, icon = Lucide.Bot)
            // The row stands for the terminal that needs the owner most: what is put off is that one.
            LaterItem(listOfNotNull(group.top), state)
            NameItems("g:" + group.key, state)
            if (group.hiddenTerms.isNotEmpty()) {
                OtMenuItem(
                    "Open closed tabs",
                    onClick = { state.menu = null; state.unhide(group.hiddenTerms.map { it.key }) },
                    icon = Lucide.PanelTop,
                    end = group.hiddenTerms.size.toString(),
                )
            }
            if (group.terms.isNotEmpty()) {
                OtMenuItem(
                    "Close its tabs",
                    onClick = { closeGroups(listOf(group), state, terminals) },
                    icon = Lucide.X,
                    isSeparated = true,
                    tooltip = "Its agents keep running",
                )
            }
            OtMenuItem(
                "Archive",
                onClick = { archiveAll(group.terms + group.hiddenTerms, state, terminals, controller, "${group.project} ${group.name}", group.key) },
                icon = Lucide.Archive,
                isSeparated = group.terms.isEmpty(),
                tooltip = "Ends its agents, keeps them in the archive",
            )
        }
        is MenuTarget.Project -> {
            val project = data.projects.firstOrNull { it.name == target.name } ?: return
            NameItems("p:" + project.name, state)
            OtMenuItem("Close its tabs", onClick = { closeGroups(project.groups, state, terminals) }, icon = Lucide.X, isSeparated = true)
            OtMenuItem(
                "Archive",
                onClick = {
                    val all = project.groups.flatMap { it.terms + it.hiddenTerms }
                    archiveAll(all, state, terminals, controller, project.label, null, project.groups.map { it.key })
                },
                icon = Lucide.Archive,
            )
        }
        is MenuTarget.Term -> {
            val term = data.term(target.key) ?: return
            val group = data.groupOf(term.key)
            if (target.key in state.pickedTabs && state.pickedTabs.size > 1 && group != null) {
                val terms = group.terms.filter { it.key in state.pickedTabs }
                LaterItem(terms, state)
                OtMenuItem("Close ${terms.size} tabs", onClick = { requestClose(terms, group.key, state, terminals) }, icon = Lucide.X)
                OtMenuItem("Archive ${terms.size}", onClick = { archiveTerms(terms, state, terminals, controller) }, icon = Lucide.Archive)
                return
            }
            LaterItem(listOf(term), state)
            NameItems(
                "t:" + term.key,
                state,
                isTab = (state.menu as? HomeMenu.Row)?.isTab == true,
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
                    "Close tab",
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
            "Close tabs",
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

/** Closes every tab of [groups]: the shells end, the agents run on with their tabs closed. */
private fun closeGroups(groups: List<HomeGroup>, state: HomeState, terminals: TermHost) {
    val terms = groups.flatMap { it.terms }
    val (shells, agents) = terms.partition { it.kind == TermKind.Shell }
    shells.forEach { shell ->
        terminals.close(shell.key)
        state.dropShell(shell.key)
    }
    groups.forEach { state.opened.remove(it.key) }
    if (agents.isNotEmpty()) hideTabs(agents, state, terminals) else state.menu = null
    if ((state.page as? HomePage.Group)?.key in groups.map { it.key }) state.page = HomePage.Otto
}

private fun copy(text: String, state: HomeState) {
    state.menu = null
    Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    state.say("Copied")
}

/** Ends every terminal of [terms]; the agents go to the archive, the group or project leaves the column. */
private fun archiveAll(
    terms: List<HomeTerm>,
    state: HomeState,
    terminals: TermHost,
    controller: HomeController,
    name: String,
    groupKey: String?,
    groupKeys: List<String> = listOfNotNull(groupKey),
) {
    archiveTerms(terms, state, terminals, controller)
    groupKeys.forEach { key -> state.opened.remove(key) }
    if ((state.page as? HomePage.Group)?.key in groupKeys) state.page = HomePage.Otto
    state.say("$name is in the archive")
}

@Composable
private fun NewAgentItems(group: HomeGroup, data: HomeData, state: HomeState, controller: HomeController) {
    var task by remember { mutableStateOf("") }
    var inWorktree by remember { mutableStateOf(true) }
    val focus = remember { FocusRequester() }
    val accounts = data.accounts
    val first = accounts.firstOrNull { (it.fiveHours ?: 0) < HOT } ?: accounts.firstOrNull()
    val start = { account: HomeAccount? ->
        state.menu = null
        controller.startAgent(group, task, account?.name, inWorktree)
    }
    OtField(
        value = task,
        onValue = { task = it },
        placeholder = "Task",
        focusRequester = focus,
        onEnter = { start(first) },
        modifier = Modifier.fillMaxWidth().padding(bottom = OtSpace.s4),
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
    if (accounts.isEmpty()) {
        OtMenuItem("Claude", onClick = { start(null) }, isCurrent = true)
    }
    accounts.forEach { account ->
        OtMenuItem(
            account.maker,
            onClick = { start(account) },
            meta = account.name,
            end = account.fiveHours?.let { "$it%" },
            isHot = (account.fiveHours ?: 0) >= HOT,
            isCurrent = account == first,
        )
    }
    OtMenuItem(
        if (inWorktree) "In a new worktree" else "In the checkout",
        onClick = { inWorktree = !inWorktree },
        icon = Lucide.GitBranch,
        isSeparated = true,
        tooltip = "Click to start it ${if (inWorktree) "in the checkout" else "in a new worktree"}",
    )
}

@Composable
private fun OpenProjectItems(data: HomeData, state: HomeState, controller: HomeController, nowMs: Long) {
    var words by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val lastAt = data.closed.groupBy { it.where }.mapValues { (_, c) -> c.maxOf { it.closedAt } }
    val repos = controller.hubs
        .map { repo -> repo to groupOfRepo(repo) }
        .filter { (repo, _) -> words.isBlank() || words.trim().split(' ').all { w -> "${repo.hub} ${repo.name} ${repo.path}".contains(w, ignoreCase = true) } }
        .sortedByDescending { (_, key) -> lastAt[key.replace('/', ' ')] ?: 0L }
        .take(SHOWN)
    val open = { repo: HubRepo, key: String ->
        state.menu = null
        if (data.group(key) == null) state.opened[key] = repo.path
        state.page = HomePage.Group(key)
    }
    OtField(
        value = words,
        onValue = { words = it },
        placeholder = "Open a project",
        icon = Lucide.Search,
        focusRequester = focus,
        onEnter = { repos.firstOrNull()?.let { (repo, key) -> open(repo, key) } },
        modifier = Modifier.fillMaxWidth().padding(bottom = OtSpace.s4),
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
    if (repos.isEmpty()) OtMenuEmpty(if (controller.hubs.isEmpty()) "No project in the vault's hubs" else "Nothing found")
    repos.forEachIndexed { index, (repo, key) ->
        OtMenuItem(
            key.substringBefore('/'),
            onClick = { open(repo, key) },
            meta = key.substringAfter('/'),
            end = lastAt[key.replace('/', ' ')]?.let { agoOf(it, nowMs) },
            isCurrent = index == 0,
        )
    }
}

/** A hub repo's group key, as the column groups agents: `hub/name`. */
private fun groupOfRepo(repo: HubRepo): String =
    "${repo.hub}/${repo.name.substringAfter(" · ", "").ifBlank { repo.path.trimEnd('/').substringAfterLast('/') }}"

private const val HOT = 85
private const val SHOWN = 12
