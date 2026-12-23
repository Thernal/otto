package io.thernal.otto.features.home.impl.presentation.view.projects.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.SquareTerminal
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.components.ot.OtMenuItem
import io.thernal.otto.features.home.impl.presentation.components.RenameDialog
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsCallbacks
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsIntent
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectItem
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectsDevice
import org.jetbrains.compose.resources.stringResource
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.projects_new_agent_here
import otto.features.home.impl.generated.resources.projects_open
import otto.features.home.impl.generated.resources.rename

/** The row pressed and held: a project or a computer. */
internal sealed interface ProjectsHeld {
    val name: String

    data class Project(
        val project: ProjectItem,
    ) : ProjectsHeld {
        override val name: String get() = project.name
    }

    data class Computer(
        val device: ProjectsDevice,
    ) : ProjectsHeld {
        override val name: String get() = device.name
    }
}

/** What the owner can do with the row they hold: a menu, and the name written after it. [onLeave] once it is over. */
@Composable
internal fun ProjectsMenu(
    held: ProjectsHeld,
    onIntent: (ProjectsIntent) -> Unit,
    callbacks: ProjectsCallbacks,
    onLeave: () -> Unit,
) {
    var isRenaming by remember(held) { mutableStateOf(false) }

    if (isRenaming) {
        RenameDialog(name = held.name, onSave = { name -> onIntent(held.named(name)) }, onDismiss = onLeave)
        return
    }
    OtMenu(at = IntOffset.Zero, onDismiss = onLeave, whose = held.name) {
        if (held is ProjectsHeld.Project) {
            OtMenuItem(
                label = stringResource(Res.string.projects_open),
                onClick = {
                    onLeave()
                    callbacks.onProject(held.project)
                },
                icon = Lucide.SquareTerminal,
            )
            OtMenuItem(
                label = stringResource(Res.string.projects_new_agent_here),
                onClick = {
                    onLeave()
                    callbacks.onNewAgent(held.project)
                },
                icon = Lucide.Bot,
            )
        }
        OtMenuItem(
            label = stringResource(Res.string.rename),
            onClick = { isRenaming = true },
            icon = Lucide.Pencil,
        )
    }
}

private fun ProjectsHeld.named(name: String): ProjectsIntent {
    return when (this) {
        is ProjectsHeld.Project -> ProjectsIntent.NameProject(macId = project.macId, id = project.id, name = name)
        is ProjectsHeld.Computer -> ProjectsIntent.NameComputer(macId = device.id, name = name)
    }
}
