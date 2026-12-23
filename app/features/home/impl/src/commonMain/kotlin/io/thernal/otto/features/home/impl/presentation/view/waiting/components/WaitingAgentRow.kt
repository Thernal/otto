package io.thernal.otto.features.home.impl.presentation.view.waiting.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.components.ot.OtState
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.home.impl.presentation.components.agoText
import io.thernal.otto.features.home.impl.presentation.model.Ago
import io.thernal.otto.features.home.impl.presentation.model.AgoUnit
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingRow
import org.jetbrains.compose.resources.stringResource
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.waiting_done

/** An agent that waits: a tap opens its terminal, a long press its menu; what finished has its Done at the end. */
@Composable
internal fun WaitingAgentRow(
    row: WaitingRow,
    onOpen: () -> Unit,
    onDone: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OtRow(
        title = row.title,
        onClick = onOpen,
        lead = { OtState(kind = row.kind) },
        line = row.line,
        time = agoText(row.ago),
        end = if (row.canBeDone) {
            {
                OtIconButton(
                    icon = Lucide.CircleCheck,
                    label = stringResource(Res.string.waiting_done),
                    onClick = onDone,
                )
            }
        } else {
            null
        },
        isMedium = row.kind != OtStateKind.Seen,
        onMenu = { onMenu() },
        modifier = modifier.padding(horizontal = OtSpace.s4),
    )
}

@DsPreview
@Composable
private fun Preview() {
    WaitingAgentRow(
        row = WaitingRow(
            key = "m|1",
            macId = "m",
            sessionId = "1",
            path = "~/p",
            kind = OtStateKind.Done,
            title = "Archive search",
            line = "Every test passes",
            ago = Ago(count = 3, unit = AgoUnit.Minutes),
            canBeDone = true,
        ),
        onOpen = {},
        onDone = {},
        onMenu = {},
    )
}
