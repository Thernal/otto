package io.thernal.otto.features.home.impl.presentation.view.projects.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.components.ot.OtState
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectItem

/** A project's row: the glyph and line of its agent that most needs the owner, and how many terminals it has. A long press opens its menu. */
@Composable
internal fun ProjectRow(
    project: ProjectItem,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OtRow(
        title = project.name,
        onClick = onClick,
        lead = { OtState(kind = project.top) },
        line = project.line,
        time = project.terminals.toString().takeIf { project.terminals > 1 },
        isMedium = true,
        onMenu = { onMenu() },
        modifier = modifier.padding(horizontal = OtSpace.s4),
    )
}
