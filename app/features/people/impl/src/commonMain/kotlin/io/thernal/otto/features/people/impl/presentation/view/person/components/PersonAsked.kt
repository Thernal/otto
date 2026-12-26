package io.thernal.otto.features.people.impl.presentation.view.person.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtHeading
import io.thernal.otto.core.designsystem.components.ot.OtRow
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import io.thernal.otto.features.people.impl.presentation.components.RequestStateMark
import io.thernal.otto.features.people.impl.presentation.components.requestStateText
import io.thernal.otto.features.people.impl.presentation.view.person.model.AskedItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_asked

/** What a person asked, the latest first; a tap opens the request. */
@Composable
internal fun PersonAsked(
    asked: ImmutableList<AskedItem>,
    onRequest: (requestId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        OtHeading(
            text = stringResource(Res.string.people_asked),
            modifier = Modifier.padding(horizontal = OtSpace.s8),
        )
        asked.forEach { item ->
            OtRow(
                title = item.command,
                onClick = { onRequest(item.id) },
                lead = { RequestStateMark(state = item.state) },
                line = if (item.state == PersonRequestState.Refused) {
                    requestStateText(state = item.state)
                } else {
                    item.error
                },
                time = item.at,
                isMono = true,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    PersonAsked(
        asked = persistentListOf(
            AskedItem(
                id = "r1",
                command = "build-shopfront",
                state = PersonRequestState.Done,
                error = null,
                at = "09:12",
            ),
        ),
        onRequest = {},
    )
}
