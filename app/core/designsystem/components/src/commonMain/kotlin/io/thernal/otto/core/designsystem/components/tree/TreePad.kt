package io.thernal.otto.core.designsystem.components.tree

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The tree's margin before its first column. */
@Composable
internal fun treePad(density: DsDensity): Dp {
    return when (density) {
        DsDensity.Touch -> DsTheme.frame.treePad
        DsDensity.Desk -> DsTheme.frame.treePadDesk
    }
}
