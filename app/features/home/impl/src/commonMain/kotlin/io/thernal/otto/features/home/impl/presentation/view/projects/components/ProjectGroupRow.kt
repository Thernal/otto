package io.thernal.otto.features.home.impl.presentation.view.projects.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.components.ot.OtState
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectGroup

/** A group's row under its project: the glyph and line of its agent that most needs the owner. */
@Composable
internal fun ProjectGroupRow(
    group: ProjectGroup,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OtRow(
        title = group.name,
        onClick = onClick,
        lead = { OtState(kind = group.state) },
        line = group.line,
        modifier = modifier.padding(start = OtSpace.s16, end = OtSpace.s4),
    )
}
