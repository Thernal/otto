package io.thernal.otto.features.people.impl.presentation.components

import androidx.compose.runtime.Composable
import com.composables.icons.lucide.CircleStop
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtIcon
import io.thernal.otto.core.designsystem.components.ot.OtState
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.people.api.domain.model.PersonRequestState

/** What became of a request, as a glyph; a refused one has none of an agent's states: nothing ran. */
@Composable
internal fun RequestStateMark(state: PersonRequestState) {
    when (state) {
        PersonRequestState.Asks -> OtState(kind = OtStateKind.Perm)
        PersonRequestState.Running -> OtState(kind = OtStateKind.Work)
        PersonRequestState.Done -> OtState(kind = OtStateKind.Done)
        PersonRequestState.Failed -> OtState(kind = OtStateKind.Fail)
        PersonRequestState.Refused -> OtIcon(icon = Lucide.CircleStop, label = requestStateText(state = state))
    }
}

@DsPreview
@Composable
private fun Preview() {
    RequestStateMark(state = PersonRequestState.Refused)
}
