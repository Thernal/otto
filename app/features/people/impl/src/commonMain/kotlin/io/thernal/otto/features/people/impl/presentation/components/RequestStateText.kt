package io.thernal.otto.features.people.impl.presentation.components

import androidx.compose.runtime.Composable
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_state_asks
import otto.features.people.impl.generated.resources.people_state_done
import otto.features.people.impl.generated.resources.people_state_failed
import otto.features.people.impl.generated.resources.people_state_refused
import otto.features.people.impl.generated.resources.people_state_running

@Composable
internal fun requestStateText(state: PersonRequestState): String {
    return when (state) {
        PersonRequestState.Asks -> stringResource(Res.string.people_state_asks)
        PersonRequestState.Running -> stringResource(Res.string.people_state_running)
        PersonRequestState.Done -> stringResource(Res.string.people_state_done)
        PersonRequestState.Failed -> stringResource(Res.string.people_state_failed)
        PersonRequestState.Refused -> stringResource(Res.string.people_state_refused)
    }
}
