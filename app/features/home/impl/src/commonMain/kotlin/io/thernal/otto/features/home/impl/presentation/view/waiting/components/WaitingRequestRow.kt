package io.thernal.otto.features.home.impl.presentation.view.waiting.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtPersonMark
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.components.ot.OtState
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.home.impl.presentation.components.agoText
import io.thernal.otto.features.home.impl.presentation.model.Ago
import io.thernal.otto.features.home.impl.presentation.model.AgoUnit
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingRequest
import io.thernal.otto.features.people.api.domain.model.PersonRequestState

/** A person's request: the command and who sent it. One that asks has their letter, one that ran its state. */
@Composable
internal fun WaitingRequestRow(
    request: WaitingRequest,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OtRow(
        title = request.command,
        onClick = onOpen,
        lead = {
            when (request.state) {
                PersonRequestState.Asks -> OtPersonMark(name = request.person)
                PersonRequestState.Running -> OtState(kind = OtStateKind.Work)
                PersonRequestState.Done -> OtState(kind = OtStateKind.Done)
                PersonRequestState.Failed -> OtState(kind = OtStateKind.Fail)
                PersonRequestState.Refused -> OtState(kind = OtStateKind.Idle)
            }
        },
        line = request.person,
        time = agoText(request.ago),
        isMono = true,
        modifier = modifier.padding(horizontal = OtSpace.s4),
    )
}

@DsPreview
@Composable
private fun Preview() {
    WaitingRequestRow(
        request = WaitingRequest(
            id = "r1",
            command = "build-shopfront",
            person = "Mira",
            state = PersonRequestState.Asks,
            ago = Ago(count = 0, unit = AgoUnit.Now),
        ),
        onOpen = {},
    )
}
