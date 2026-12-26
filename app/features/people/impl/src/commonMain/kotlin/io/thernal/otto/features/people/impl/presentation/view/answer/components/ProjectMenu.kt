package io.thernal.otto.features.people.impl.presentation.view.answer.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.composables.icons.lucide.FolderGit2
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.components.ot.OtMenuItem
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.people.impl.domain.model.RequestProject
import io.thernal.otto.features.people.impl.presentation.components.PeopleLine
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_project
import otto.features.people.impl.generated.resources.people_projects_none

/** The computer's projects, one of them chosen by a tap. */
@Composable
internal fun ProjectMenu(
    projects: ImmutableList<RequestProject>,
    path: String?,
    onChoose: (path: String) -> Unit,
    onDismiss: () -> Unit,
) {
    OtMenu(at = IntOffset.Zero, onDismiss = onDismiss, whose = stringResource(Res.string.people_project)) {
        if (projects.isEmpty()) {
            PeopleLine(text = stringResource(Res.string.people_projects_none))
        }
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            projects.forEach { project ->
                OtMenuItem(
                    label = project.name,
                    onClick = { onChoose(project.path) },
                    icon = Lucide.FolderGit2,
                    isCurrent = project.path == path,
                )
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    ProjectMenu(
        projects = persistentListOf(RequestProject(name = "Shopfront", path = "~/Projects/shopfront")),
        path = null,
        onChoose = {},
        onDismiss = {},
    )
}
