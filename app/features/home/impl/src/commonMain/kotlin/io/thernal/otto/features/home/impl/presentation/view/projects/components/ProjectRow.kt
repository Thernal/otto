package io.thernal.otto.features.home.impl.presentation.view.projects.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtChevron
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.components.ot.OtState
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectItem

/** A project's row: it folds; folded, the glyph of what most needs the owner in it. */
@Composable
internal fun ProjectRow(
    project: ProjectItem,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val top = project.top
    OtRow(
        title = project.name,
        onClick = onToggle,
        lead = { OtChevron(isOpen = project.isOpen) },
        isMedium = true,
        end = if (!project.isOpen && top != null) {
            { OtState(kind = top) }
        } else {
            null
        },
        modifier = modifier.padding(horizontal = OtSpace.s4),
    )
}
