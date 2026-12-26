package io.thernal.otto.features.people.impl.presentation.view.answer.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import io.thernal.otto.features.people.impl.presentation.components.RequestStateMark
import io.thernal.otto.features.people.impl.presentation.components.requestStateText
import io.thernal.otto.features.people.impl.presentation.preview.PreviewRequest

/** What became of an answered request; a tap opens the agent that does it, or did. */
@Composable
internal fun RequestOutcome(
    request: PersonRequest,
    onAgent: (macId: String, sessionId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    OtRow(
        title = requestStateText(state = request.state),
        onClick = request.sessionId?.let { sessionId -> { onAgent(request.macId, sessionId) } },
        lead = { RequestStateMark(state = request.state) },
        line = request.error ?: request.mac,
        modifier = modifier,
    )
}

@DsPreview
@Composable
private fun Preview() {
    RequestOutcome(request = PreviewRequest.copy(state = PersonRequestState.Running), onAgent = { _, _ -> })
}
