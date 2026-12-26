package io.thernal.otto.features.people.impl.presentation.view.person

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.people.api.domain.model.PersonCommand
import io.thernal.otto.features.people.impl.presentation.components.PeopleLine
import io.thernal.otto.features.people.impl.presentation.preview.PreviewPerson
import io.thernal.otto.features.people.impl.presentation.view.person.components.PersonAlways
import io.thernal.otto.features.people.impl.presentation.view.person.components.PersonAsked
import io.thernal.otto.features.people.impl.presentation.view.person.components.PersonMatch
import io.thernal.otto.features.people.impl.presentation.view.person.components.PersonRemoveBar
import io.thernal.otto.features.people.impl.presentation.view.person.components.RemoveSheet
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonIntent
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonState
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_asked_none
import otto.features.people.impl.generated.resources.people_person_gone

@Composable
internal fun PersonContent(
    state: State<PersonState>,
    onIntent: (PersonIntent) -> Unit,
    onRequest: (requestId: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screen = state.value
    val person = screen.person
    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (person != null && !person.isIn) {
                PersonMatch(person = person, isSending = screen.isSending, onIntent = onIntent, onBack = onBack)
            } else {
                OtAppBar(title = person?.name.orEmpty(), onBack = onBack)
                PersonLists(
                    screen = screen,
                    onStop = { command -> onIntent(PersonIntent.Stop(command = command)) },
                    onRequest = onRequest,
                    modifier = Modifier.weight(1f),
                )
                if (person != null) {
                    PersonRemoveBar(name = person.name, onRemove = { onIntent(PersonIntent.AskRemove) })
                }
            }
        }
    }
    if (person != null && screen.isRemoving) {
        RemoveSheet(
            name = person.name,
            onRemove = { onIntent(PersonIntent.ConfirmRemove) },
            onDismiss = { onIntent(PersonIntent.CancelRemove) },
        )
    }
}

@Composable
private fun PersonLists(
    screen: PersonState,
    onStop: (command: String) -> Unit,
    onRequest: (requestId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(start = OtSpace.s12, end = OtSpace.s12, top = OtSpace.s8, bottom = OtSpace.s24),
        verticalArrangement = Arrangement.spacedBy(OtSpace.s24),
    ) {
        val always = screen.person?.always.orEmpty()
        if (always.isNotEmpty()) {
            PersonAlways(commands = always.map(PersonCommand::name).toImmutableList(), onStop = onStop)
        }
        when {
            screen.asked.isNotEmpty() -> PersonAsked(asked = screen.asked, onRequest = onRequest)
            screen.person != null -> PeopleLine(text = stringResource(Res.string.people_asked_none))
            screen.isLoaded -> PeopleLine(text = stringResource(Res.string.people_person_gone))
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    PersonContent(
        state = rememberUpdatedState(PersonState(isLoaded = true, person = PreviewPerson)),
        onIntent = {},
        onRequest = {},
        onBack = {},
    )
}
