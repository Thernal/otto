package io.thernal.otto.features.home.impl.presentation.view.projects.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtChevron
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.components.ot.OtState
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectsDevice
import org.jetbrains.compose.resources.stringResource
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.projects_offline

/** A computer's row: it folds; folded, it has the glyph of what most needs the owner on it. A long press opens its menu. */
@Composable
internal fun ProjectsDeviceRow(
    device: ProjectsDevice,
    onToggle: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val top = device.top
    OtRow(
        title = device.name,
        onClick = onToggle,
        lead = { OtChevron(isOpen = device.isOpen) },
        time = stringResource(Res.string.projects_offline).takeIf { !device.isOnline },
        isMedium = true,
        onMenu = { onMenu() },
        isStale = !device.isOnline,
        end = top?.takeIf { !device.isOpen }?.let { kind ->
            { OtState(kind = kind) }
        },
        modifier = modifier.padding(horizontal = OtSpace.s4),
    )
}
