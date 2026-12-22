package io.thernal.otto.features.home.impl.presentation.view.waiting.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import io.thernal.otto.core.designsystem.components.ot.OtCheckbox
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.features.home.impl.presentation.components.agoText
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingLook

/** A finished agent waiting for a look: the circle says done, the row opens it. */
@Composable
internal fun WaitingLookRow(
    look: WaitingLook,
    onDone: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OtRow(
        title = look.title,
        onClick = onOpen,
        lead = {
            Box(
                modifier = Modifier
                    .size(OtTheme.metrics.targetMin)
                    .clickable(role = Role.Checkbox, onClick = onDone),
                contentAlignment = Alignment.Center,
            ) {
                OtCheckbox(checked = false, isCircle = true)
            }
        },
        line = look.line,
        time = agoText(look.ago),
        isMedium = true,
        modifier = modifier.padding(horizontal = OtSpace.s4),
    )
}
