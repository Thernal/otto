package io.thernal.otto.features.home.impl.presentation.view

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.testing.PhoneShots
import io.thernal.otto.features.home.impl.presentation.model.Ago
import io.thernal.otto.features.home.impl.presentation.model.AgoUnit
import io.thernal.otto.features.home.impl.presentation.view.home.components.HomeFrame
import io.thernal.otto.features.home.impl.presentation.view.home.components.HomeTabBar
import io.thernal.otto.features.home.impl.presentation.view.home.model.HomeTab
import io.thernal.otto.features.home.impl.presentation.view.numbers.NumbersContent
import io.thernal.otto.features.home.impl.presentation.view.numbers.contract.NumbersState
import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersGroup
import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersMeter
import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersMeterName
import io.thernal.otto.features.home.impl.presentation.components.RenameDialog
import io.thernal.otto.features.home.impl.presentation.view.projects.ProjectsContent
import io.thernal.otto.features.home.impl.presentation.view.projects.components.ProjectsHeld
import io.thernal.otto.features.home.impl.presentation.view.projects.components.ProjectsMenu
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsCallbacks
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsState
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectItem
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectsDevice
import io.thernal.otto.features.home.impl.presentation.view.waiting.WaitingContent
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingCallbacks
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingState
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingAnswer
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingAsk
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingFile
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingReply
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingRow
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf

/** The home's places as a phone draws them, for a look beside the design; see [PhoneShots]. */
class PlacesShotTest {
    private val shots = PhoneShots()

    @Test
    fun waiting() {
        shots.shoot("waiting") { Place(HomeTab.Waiting) { Waiting(WaitingSample) } }
        shots.shoot("waiting-empty") { Place(HomeTab.Waiting) { Waiting(WaitingState(isLoaded = true)) } }
    }

    @Test
    fun projects() {
        shots.shoot("projects") { Place(HomeTab.Projects) { Projects(ProjectsSample) } }
        shots.shoot("projects-one") {
            Place(HomeTab.Projects) {
                Projects(ProjectsSample.copy(devices = persistentListOf(ProjectsSample.devices.first())))
            }
        }
        shots.shoot("projects-menu") {
            Place(HomeTab.Projects) {
                Projects(ProjectsSample)
                ProjectsMenu(
                    held = ProjectsHeld.Project(project = HomeProjects.first()),
                    onIntent = {},
                    callbacks = ProjectsCallbacks(onProject = {}, onArchive = {}, onNewAgent = {}),
                    onLeave = {},
                )
            }
        }
        shots.shoot("rename", keyboard = 300) {
            Place(HomeTab.Projects) {
                Projects(ProjectsSample)
                RenameDialog(name = "lantern", onSave = {}, onDismiss = {})
            }
        }
        shots.shoot("projects-empty") { Place(HomeTab.Projects) { Projects(ProjectsState(isLoaded = true)) } }
    }

    @Test
    fun numbers() {
        shots.shoot("numbers") {
            Place(HomeTab.Numbers) { NumbersContent(state = rememberUpdatedState(NumbersSample), onSettings = {}) }
        }
    }
}

@Composable
private fun Place(
    tab: HomeTab,
    content: @Composable () -> Unit,
) {
    HomeFrame(
        bar = { modifier -> HomeTabBar(tab = tab, waiting = 3, asks = 1, onSelect = {}, modifier = modifier) },
        place = content,
    )
}

@Composable
private fun Waiting(state: WaitingState) {
    WaitingContent(
        state = rememberUpdatedState(state),
        onIntent = {},
        callbacks = WaitingCallbacks(onAgent = { _, _ -> }, onFile = {}, onRequest = {}),
    )
}

@Composable
private fun Projects(state: ProjectsState) {
    ProjectsContent(
        state = rememberUpdatedState(state),
        onIntent = {},
        callbacks = ProjectsCallbacks(onProject = {}, onArchive = {}, onNewAgent = {}),
    )
}

private val WaitingSample = WaitingState(
    isLoaded = true,
    asks = persistentListOf(
        WaitingAsk(
            id = "1",
            key = "m|s1",
            macId = "m",
            sessionId = "s1",
            kind = OtStateKind.Perm,
            title = "Arxivdə axtarış",
            where = "Otto mac",
            ask = "Run the archive tests?",
            code = "cargo test archive",
            answers = persistentListOf(
                WaitingAnswer(OtEmphasis.Secondary, WaitingReply.Permit(isAllowed = false)),
                WaitingAnswer(OtEmphasis.Primary, WaitingReply.Permit(isAllowed = true)),
            ),
        ),
        WaitingAsk(
            id = "2",
            key = "m|s2",
            macId = "m",
            sessionId = "s2",
            kind = OtStateKind.Ask,
            title = "Şərh siyahısı",
            where = "Artoo Desktop",
            ask = "Keep resolved threads folded?",
            code = null,
            answers = persistentListOf(
                WaitingAnswer(OtEmphasis.Secondary, WaitingReply.Choose("no", "No")),
                WaitingAnswer(OtEmphasis.Primary, WaitingReply.Choose("yes", "Yes")),
            ),
        ),
    ),
    needs = persistentListOf(row("8", "Kestrel release", "API Error: 529 overloaded", 1, OtStateKind.Fail)),
    files = persistentListOf(
        WaitingFile("f", "report.md", "What the tests found", Ago(count = 4, unit = AgoUnit.Minutes)),
    ),
    finished = persistentListOf(
        row("3", "Diff rəngləri", "The colours follow the theme now", 3, OtStateKind.Done),
        row("4", "Sinxronizasiya təklifi", "The proposal is in sync-proposal.md", 5, OtStateKind.Done),
        row("5", "Bildirişlər", "Replies open their thread", 6, OtStateKind.Seen),
    ),
    later = persistentListOf(row("6", "Sinxronizasiya", "The sync now retries twice", 9, OtStateKind.Later)),
)

private fun row(
    key: String,
    title: String,
    line: String,
    hours: Long,
    kind: OtStateKind,
): WaitingRow {
    return WaitingRow(
        key = key,
        macId = "m",
        sessionId = key,
        kind = kind,
        title = title,
        line = line,
        ago = Ago(count = hours, unit = AgoUnit.Hours),
        canBeDone = kind != OtStateKind.Fail,
    )
}

private val HomeProjects = persistentListOf(
    ProjectItem("home", "Otto", "Otto", "~/code/otto", OtStateKind.Perm, "Run cargo test archive?", terminals = 3),
    ProjectItem("home", "Artoo", "Artoo", "~/code/artoo", OtStateKind.Done, "Replies open their thread", terminals = 1),
    ProjectItem("home", "~/code/lantern", "lantern", "~/code/lantern", OtStateKind.Idle, "", terminals = 2),
)

private val ProjectsSample = ProjectsState(
    isLoaded = true,
    devices = persistentListOf(
        ProjectsDevice("home", "Home", isOnline = true, isOpen = true, top = OtStateKind.Perm, projects = HomeProjects),
        ProjectsDevice("work", "Work", isOnline = true, isOpen = false, top = OtStateKind.Ask, projects = HomeProjects),
        ProjectsDevice("old", "Studio", isOnline = false, isOpen = false, top = null, projects = persistentListOf()),
    ),
)

private val NumbersSample = NumbersState(
    computers = persistentListOf(
        NumbersGroup(
            key = "home",
            name = "Home",
            meters = persistentListOf(
                NumbersMeter(NumbersMeterName.Cpu, 41, "41%"),
                NumbersMeter(NumbersMeterName.Memory, 61, "9.8", "16 GB"),
                NumbersMeter(NumbersMeterName.Storage, 86, "428", "494 GB"),
                NumbersMeter(NumbersMeterName.Agents, 50, "4", "8"),
            ),
            building = "Artoo Design",
        ),
        NumbersGroup(
            key = "work",
            name = "Work",
            meters = persistentListOf(NumbersMeter(NumbersMeterName.Memory, 66, "11.9", "18 GB")),
            offlineSince = Ago(3, AgoUnit.Hours),
        ),
    ),
    accounts = persistentListOf(
        account("personal", 33, 18, 83),
        account("work", 8, 14, 2),
        account("studio", 91, 62, 40),
    ),
)

private fun account(
    name: String,
    hours: Int,
    week: Int,
    today: Int,
): NumbersGroup {
    return NumbersGroup(
        key = name,
        name = name,
        meters = persistentListOf(
            NumbersMeter(NumbersMeterName.FiveHours, hours, "$hours%", end = "19:00"),
            NumbersMeter(NumbersMeterName.Week, week, "$week%", end = "Thu"),
            NumbersMeter(NumbersMeterName.Today, today, "$today%"),
        ),
    )
}
