package io.thernal.otto.features.people.impl.presentation.view.answer.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.FolderGit2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import io.thernal.otto.core.designsystem.components.ot.OtGroup
import io.thernal.otto.core.designsystem.components.ot.OtGroupRow
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_computer
import otto.features.people.impl.generated.resources.people_goes_to
import otto.features.people.impl.generated.resources.people_project
import otto.features.people.impl.generated.resources.people_project_choose

/** Where allowed work goes: a new agent in a [project] of the [computer] that was asked. */
@Composable
internal fun RequestPlace(
    project: String?,
    computer: String,
    onProject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OtGroup(title = stringResource(Res.string.people_goes_to), modifier = modifier) {
        OtGroupRow(
            title = stringResource(Res.string.people_project),
            icon = Lucide.FolderGit2,
            onClick = onProject,
            value = project ?: stringResource(Res.string.people_project_choose),
            isFirst = true,
            isOpening = true,
        )
        OtGroupRow(
            title = stringResource(Res.string.people_computer),
            icon = Lucide.Monitor,
            onClick = null,
            value = computer,
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    RequestPlace(project = "Shopfront", computer = "Work-Mac", onProject = {})
}
