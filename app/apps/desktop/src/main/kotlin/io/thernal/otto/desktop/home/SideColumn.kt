package io.thernal.otto.desktop.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import io.thernal.otto.core.designsystem.components.ot.OtChevron
import io.thernal.otto.core.designsystem.components.ot.OtField
import io.thernal.otto.core.designsystem.components.ot.OtFieldSize
import io.thernal.otto.core.designsystem.components.ot.OtIcon
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.components.ot.OtKeyHintPlace
import io.thernal.otto.core.designsystem.components.ot.OtRename
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.components.ot.OtSectionHead
import io.thernal.otto.core.designsystem.components.ot.OtState
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.components.ot.OttoMark
import io.thernal.otto.core.designsystem.components.ot.otKeyHint
import io.thernal.otto.core.designsystem.components.ot.otTopRule
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import kotlinx.datetime.TimeZone

/**
 * The left column: Otto, then Waiting, Projects and Archive as sections that fold, the open ones sharing the height
 * as the owner dragged it; Worktrees one line at the bottom. Rows are picked together with Command or Shift.
 */
@Composable
fun SideColumn(
    data: HomeData,
    state: HomeState,
    controller: HomeController,
    nowMs: Long,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    Column(
        modifier
            .width(state.sideWidth)
            .fillMaxHeight()
            .background(colors.background01)
            .padding(top = OtSpace.s8),
    ) {
        OtRow(
            title = "Otto",
            onClick = { state.page = HomePage.Otto },
            lead = { OttoMark() },
            isMedium = true,
            isSelected = state.page == HomePage.Otto,
            modifier = Modifier.padding(horizontal = OtSpace.s8).otKeyHint(HomeChords.Otto.label(), OtKeyHintPlace.End),
        )
        val groups = shownProjects(data, state)
        val order = waitingRows(data) + projectRows(groups, data, state)
        val keys = rowsShown(data, state).zip(HomeChords.Rows) { row, chord -> row to chord.label() }.toMap()
        SectionStack(
            sections = listOf(
                StackSection(SECTION_WAITING, state.isOpen(SECTION_WAITING), { WaitingHead(data, state) }, { WaitingBody(data, state, nowMs, order, keys) }),
                StackSection(SECTION_PROJECTS, state.isOpen(SECTION_PROJECTS), { ProjectsHead(groups, state) }, { ProjectsBody(groups, data, state, order, keys) }),
                StackSection(SECTION_ARCHIVE, state.isOpen(SECTION_ARCHIVE), { ArchiveHead(state) }, { ArchiveBody(data, state, controller, nowMs) }),
            ),
            shares = state.sectionShares,
            onShares = { shares -> state.sectionShares.putAll(shares) },
            onDone = state::saveSizes,
            modifier = Modifier.weight(1f).padding(top = OtSpace.s8),
        )
        val canGo = controller.trees.orEmpty().filter { it.canGo }.sumOf { it.bytes }
        Box(Modifier.otTopRule(colors.border01).padding(start = OtSpace.s8, end = OtSpace.s8, top = OtSpace.s6, bottom = OtSpace.s8)) {
            OtRow(
                title = "Worktrees",
                onClick = { state.page = HomePage.Trees },
                lead = { OtIcon(Lucide.GitBranch) },
                isSelected = state.page == HomePage.Trees,
                modifier = Modifier.otKeyHint(HomeChords.Trees.label(), OtKeyHintPlace.End),
                end = if (canGo > 0) {
                    { BasicText(sizeOf(canGo), style = OtTheme.type.small.copy(color = colors.content05, fontFeatureSettings = "tnum")) }
                } else {
                    null
                },
            )
        }
    }
}

/** The projects as the column shows them: a group whose every tab the owner closed is left out, unless it is shown. */
private fun shownProjects(data: HomeData, state: HomeState): List<HomeProject> =
    data.projects.map { project ->
        project.copy(groups = project.groups.filter { g -> g.terms.isNotEmpty() || g.key in state.opened || state.page == HomePage.Group(g.key) })
    }.filter { it.groups.isNotEmpty() }

private fun waitingRows(data: HomeData): List<String> = data.asks.map { "t:" + it.key } + data.looks.map { "l:" + it.key }

private fun projectRows(projects: List<HomeProject>, data: HomeData, state: HomeState): List<String> =
    projects.filter { state.isProjectOpen(it.name, isActive(it, data)) }.flatMap { p -> p.groups.map { "g:" + it.key } }

/** The rows the column's open sections hold, from its top: the first nine have a key each. */
fun rowsShown(data: HomeData, state: HomeState): List<String> {
    val waiting = if (state.isOpen(SECTION_WAITING)) waitingRows(data) else emptyList()
    val projects = if (state.isOpen(SECTION_PROJECTS)) projectRows(shownProjects(data, state), data, state) else emptyList()
    return waiting + projects
}

/** What the column calls [row]. */
fun rowName(row: String, data: HomeData): String {
    val key = row.substringAfter(':')
    return when (row.substringBefore(':')) {
        "t" -> data.term(key)?.title
        "l" -> data.looks.firstOrNull { it.key == key }?.title
        else -> data.group(key)?.let { "${it.project} ${it.name}" }
    }.orEmpty()
}

private val newStates = setOf(OtStateKind.Perm, OtStateKind.Ask, OtStateKind.Fail, OtStateKind.Done)

/** Opens [row]: the terminal that asks, what waits for a look, or a group's page. */
fun openRow(row: String, data: HomeData, state: HomeState) {
    val key = row.substringAfter(':')
    val kind = row.substringBefore(':')
    if (kind == "g") {
        // What the row speaks of, when it is new; else the tab it was left on.
        data.group(key)?.top?.takeIf { it.state in newStates }?.let { state.tabOf[key] = it.key }
        state.page = HomePage.Group(key)
        return
    }
    val term = if (kind == "t") data.term(key) else data.looks.firstOrNull { it.key == key }?.term
    val group = term?.let { data.groupOf(it.key) }
    when {
        term != null && group != null -> openTerm(state, group, term)
        kind == "l" -> state.page = HomePage.Look(key)
    }
}

/** The field in the place of the name [name] while the owner writes another, in a row ([isTab] false) or a tab. */
fun renameOf(name: String, state: HomeState, isTab: Boolean = false): OtRename? {
    if (state.editing != HomeEdit(name, isTab)) return null
    return OtRename(
        onDone = { typed ->
            state.editing = null
            state.rename(name, typed)
        },
        onCancel = { state.editing = null },
    )
}

private fun isActive(project: HomeProject, data: HomeData): Boolean =
    project.terms.any { it.state.ordinal <= OtStateKind.Pending.ordinal } || data.projects.size <= OPEN_ALL_UNDER

/** A row's place in the window, so its menu opens where the pointer is. */
@Composable
private fun rememberAnchor(): MutableState<Offset> = remember { mutableStateOf(Offset.Zero) }

private fun Modifier.anchor(at: MutableState<Offset>): Modifier = onGloballyPositioned { at.value = it.positionInWindow() }

private fun MutableState<Offset>.at(local: Offset): IntOffset = IntOffset((value.x + local.x).toInt(), (value.y + local.y).toInt())

@Composable
private fun WaitingHead(data: HomeData, state: HomeState) {
    OtSectionHead(
        title = "Waiting",
        isOpen = state.isOpen(SECTION_WAITING),
        onToggle = { state.toggle(SECTION_WAITING) },
        folded = when {
            data.asks.isNotEmpty() -> ({ OtState(OtStateKind.top(data.asks.map { it.state }) ?: OtStateKind.Ask, count = data.asks.size) })
            data.newLooks.isNotEmpty() -> ({ OtState(OtStateKind.Look, count = data.newLooks.size) })
            data.looks.isNotEmpty() -> ({ OtState(OtStateKind.Later, count = data.looks.size) })
            else -> null
        },
    )
}

@Composable
private fun WaitingBody(data: HomeData, state: HomeState, nowMs: Long, order: List<String>, keys: Map<String, String>) {
    val looks = data.looks
    if (data.asks.isEmpty() && looks.isEmpty()) {
        Nil("Nothing waits")
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = OtSpace.s8)) {
        items(data.asks, key = { "ask:" + it.key }) { term ->
            val anchor = rememberAnchor()
            val group = data.groupOf(term.key)
            val key = "t:" + term.key
            OtRow(
                title = term.title,
                line = term.now,
                onClick = { state.pick(key, order, onAgain = { state.editing = HomeEdit(key) }) { openRow(key, data, state) } },
                rename = renameOf(key, state),
                lead = { OtState(term.state) },
                isSelected = isShowing(state, group, term),
                isPicked = key in state.picked,
                isMarked = (state.menu as? HomeMenu.Row)?.target == MenuTarget.Term(term.key),
                onMenu = { local -> state.menu = HomeMenu.Row(anchor.at(local), MenuTarget.Term(term.key)) },
                modifier = Modifier.animateItem().anchor(anchor).otKeyHint(keys[key], OtKeyHintPlace.End),
            )
        }
        items(looks, key = { "look:" + it.key }) { look ->
            val anchor = rememberAnchor()
            val term = look.term
            val group = term?.let { data.groupOf(it.key) }
            val key = "l:" + look.key
            OtRow(
                title = look.title,
                line = look.line,
                time = agoOf(look.at, nowMs),
                onClick = {
                    state.pick(key, order, onAgain = { if (term != null) state.editing = HomeEdit("t:" + term.key) }) {
                        openRow(key, data, state)
                    }
                },
                rename = term?.let { renameOf("t:" + it.key, state) },
                lead = { OtState(look.kind) },
                isMedium = true,
                isSelected = (term != null && isShowing(state, group, term)) || state.page == HomePage.Look(look.key),
                isPicked = key in state.picked,
                isMarked = (state.menu as? HomeMenu.Row)?.target == MenuTarget.Look(look.key),
                onMenu = { local -> state.menu = HomeMenu.Row(anchor.at(local), MenuTarget.Look(look.key)) },
                modifier = Modifier.animateItem().anchor(anchor).otKeyHint(keys[key], OtKeyHintPlace.End),
            )
        }
    }
}

@Composable
private fun ProjectsHead(projects: List<HomeProject>, state: HomeState) {
    val plus = rememberAnchor()
    val top = OtStateKind.top(projects.flatMap { p -> p.terms.map { it.state } }.filter { it != OtStateKind.Idle })
    OtSectionHead(
        title = "Projects",
        isOpen = state.isOpen(SECTION_PROJECTS),
        onToggle = { state.toggle(SECTION_PROJECTS) },
        folded = top?.let { kind -> { OtState(kind) } },
        headEnd = {
            Box(Modifier.anchor(plus).onGloballyPositioned { state.projectKeyAt = plus.at(Offset(0f, 30f)) }) {
                OtIconButton(
                    Lucide.Plus,
                    "Open a project",
                    onClick = { state.menu = HomeMenu.OpenProject(plus.at(Offset(0f, 30f))) },
                    isOn = state.menu is HomeMenu.OpenProject,
                    tooltip = HomeChords.OpenProject.after("Open a project"),
                    modifier = Modifier.otKeyHint(HomeChords.OpenProject.label()),
                )
            }
        },
    )
}

@Composable
private fun ProjectsBody(projects: List<HomeProject>, data: HomeData, state: HomeState, order: List<String>, keys: Map<String, String>) {
    if (projects.isEmpty()) {
        Nil("No project open")
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = OtSpace.s8)) {
        projects.forEach { project ->
            val isActive = isActive(project, data)
            val isProjectOpen = state.isProjectOpen(project.name, isActive)
            item(key = "p:" + project.name) {
                val anchor = rememberAnchor()
                val projectTop = OtStateKind.top(project.terms.map { it.state }.filter { it != OtStateKind.Idle })
                OtRow(
                    title = project.label,
                    onClick = { state.toggleProject(project.name, isActive) },
                    rename = renameOf("p:" + project.name, state),
                    lead = { OtChevron(isProjectOpen) },
                    isMedium = true,
                    end = if (!isProjectOpen && projectTop != null) ({ OtState(projectTop, label = summaryOf(project.terms)) }) else null,
                    isMarked = (state.menu as? HomeMenu.Row)?.target == MenuTarget.Project(project.name),
                    onMenu = { local -> state.menu = HomeMenu.Row(anchor.at(local), MenuTarget.Project(project.name)) },
                    modifier = Modifier.animateItem().anchor(anchor).padding(top = OtSpace.s2),
                )
            }
            if (isProjectOpen) {
                items(project.groups, key = { "g:" + it.key }) { group ->
                    val anchor = rememberAnchor()
                    val top1 = group.top
                    val key = "g:" + group.key
                    OtRow(
                        title = group.name,
                        line = top1?.let { it.now.ifBlank { it.title } } ?: if (group.hiddenTerms.isEmpty()) "No terminal" else "${group.hiddenTerms.size} closed tabs",
                        onClick = { state.pick(key, order, onAgain = { state.editing = HomeEdit(key) }) { openRow(key, data, state) } },
                        rename = renameOf(key, state),
                        lead = { OtState(top1?.state ?: OtStateKind.Idle) },
                        isSelected = state.page == HomePage.Group(group.key),
                        isPicked = key in state.picked,
                        isMarked = (state.menu as? HomeMenu.Row)?.target == MenuTarget.Group(group.key),
                        onMenu = { local -> state.menu = HomeMenu.Row(anchor.at(local), MenuTarget.Group(group.key)) },
                        modifier = Modifier.animateItem().anchor(anchor).padding(start = OtSpace.s12).otKeyHint(keys[key], OtKeyHintPlace.End),
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchiveHead(state: HomeState) {
    OtSectionHead(
        title = "Archive",
        isOpen = state.isOpen(SECTION_ARCHIVE),
        onToggle = { state.toggle(SECTION_ARCHIVE) },
        modifier = Modifier.otKeyHint(HomeChords.Find.label(), OtKeyHintPlace.End),
    )
}

@Composable
private fun ArchiveBody(data: HomeData, state: HomeState, controller: HomeController, nowMs: Long) {
    val zone = remember { TimeZone.currentSystemDefault() }
    val search = remember { FocusRequester() }
    LaunchedEffect(state.isFindAsked) {
        if (state.isFindAsked) {
            search.requestFocus()
            state.isFindAsked = false
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = OtSpace.s8)) {
        OtField(
            value = state.find,
            onValue = { words ->
                state.find = words
                controller.search(words, data.computers.filter { it.offlineSince == null }.map { it.id })
            },
            placeholder = "Search",
            size = OtFieldSize.Slim,
            icon = Lucide.Search,
            focusRequester = search,
            modifier = Modifier.fillMaxWidth().padding(bottom = OtSpace.s4),
        )
        val rows = if (state.find.isBlank()) data.closed else controller.found.orEmpty()
        if (rows.isEmpty()) {
            Nil(if (state.find.isBlank()) "Nothing archived" else if (controller.found == null) "Searching" else "Nothing found")
            return@Column
        }
        val days = rows.take(ARCHIVE_SHOWN).groupBy { dayOf(it.closedAt, nowMs, zone) }
        LazyColumn(Modifier.fillMaxSize()) {
            days.forEach { (day, closed) ->
                item(key = "d:$day") {
                    BasicText(
                        day,
                        style = OtTheme.type.small.copy(color = OtTheme.colors.content05),
                        modifier = Modifier.animateItem().padding(start = OtSpace.s8, end = OtSpace.s8, top = OtSpace.s8, bottom = OtSpace.s2),
                    )
                }
                items(closed, key = { "c:" + it.macId + it.sessionId }) { c ->
                    OtRow(
                        title = c.title,
                        line = c.where.ifBlank { c.result?.lineSequence()?.firstOrNull() },
                        time = clockOf(c.closedAt, zone),
                        onClick = { controller.continueClosed(c, data) },
                        tooltip = "Continue in ${c.where.ifBlank { "its folder" }}",
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun Nil(text: String) {
    BasicText(text, style = OtTheme.type.body.copy(color = OtTheme.colors.content05), modifier = Modifier.padding(horizontal = OtSpace.s8, vertical = OtSpace.s4))
}

/** Opens [term] in its [group]: the group's page, that tab (opened again when the owner had closed it). */
fun openTerm(state: HomeState, group: HomeGroup, term: HomeTerm) {
    state.unhide(listOf(term.key))
    state.tabOf[group.key] = term.key
    state.page = HomePage.Group(group.key)
}

private fun isShowing(state: HomeState, group: HomeGroup?, term: HomeTerm): Boolean =
    group != null && state.page == HomePage.Group(group.key) && (state.tabOf[group.key] ?: group.top?.key) == term.key

/** What a folded project's glyph says: how many terminals are in each state. */
private fun summaryOf(terms: List<HomeTerm>): String =
    OtStateKind.entries.filter { it != OtStateKind.Idle }.mapNotNull { kind ->
        terms.count { it.state == kind }.takeIf { it > 0 }?.let { "$it ${kind.word.lowercase()}" }
    }.joinToString(", ")

/** A size as the window says it: `15 MB`, `3 GB`, `1.8 GB`. */
fun sizeOf(bytes: Long): String {
    val gb = bytes / 1_073_741_824.0
    return when {
        gb < 1 -> "${(bytes / 1_048_576.0).toInt()} MB"
        gb < 10 && gb % 1 >= 0.05 -> "${(gb * 10).toInt() / 10.0} GB"
        else -> "${gb.toInt()} GB"
    }
}

const val SECTION_WAITING = "waiting"
const val SECTION_PROJECTS = "projects"
const val SECTION_ARCHIVE = "archive"
private const val OPEN_ALL_UNDER = 3
private const val ARCHIVE_SHOWN = 200
