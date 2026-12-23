package io.thernal.otto.features.home.impl.presentation.view.waiting.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtHeading
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import org.jetbrains.compose.resources.stringResource
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.waiting_done_all

/** The name of a part of Waiting and how many wait in it, with [onDoneAll] a key that is done with all of them. */
@Composable
internal fun WaitingHeading(
    title: String,
    count: Int,
    modifier: Modifier = Modifier,
    onDoneAll: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .heightIn(min = OtTheme.metrics.control)
            .padding(start = OtSpace.s16, end = OtSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OtHeading(text = "$title $count", modifier = Modifier.weight(1f))
        if (onDoneAll != null) {
            OtButton(
                label = stringResource(Res.string.waiting_done_all),
                onClick = onDoneAll,
                emphasis = OtEmphasis.Ghost,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    WaitingHeading(title = "Finished", count = 3, onDoneAll = {})
}
