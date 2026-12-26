package io.thernal.otto.features.people.impl.presentation.view.answer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActionBar
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.people.api.domain.model.PersonRequestState
import io.thernal.otto.features.people.impl.presentation.components.PeopleLine
import io.thernal.otto.features.people.impl.presentation.preview.PreviewRequest
import io.thernal.otto.features.people.impl.presentation.view.answer.components.AlwaysSheet
import io.thernal.otto.features.people.impl.presentation.view.answer.components.ProjectMenu
import io.thernal.otto.features.people.impl.presentation.view.answer.components.RequestOutcome
import io.thernal.otto.features.people.impl.presentation.view.answer.components.RequestPlace
import io.thernal.otto.features.people.impl.presentation.view.answer.components.RequestWords
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerIntent
import io.thernal.otto.features.people.impl.presentation.view.answer.contract.AnswerState
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_allow_once
import otto.features.people.impl.generated.resources.people_always
import otto.features.people.impl.generated.resources.people_no
import otto.features.people.impl.generated.resources.people_request_gone

/** What a person's agent asks, whole, and the owner's answer to it; answered, what became of it. */
@Composable
internal fun AnswerContent(
    state: State<AnswerState>,
    onIntent: (AnswerIntent) -> Unit,
    onAgent: (macId: String, sessionId: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screen = state.value
    val request = screen.request
    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            OtAppBar(title = request?.command.orEmpty(), onBack = onBack, isMono = true)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = OtSpace.s12, end = OtSpace.s12, top = OtSpace.s8, bottom = OtSpace.s24),
                verticalArrangement = Arrangement.spacedBy(OtSpace.s24),
            ) {
                if (request != null) {
                    RequestWords(request = request, modifier = Modifier.padding(horizontal = OtSpace.s8))
                    if (request.state == PersonRequestState.Asks) {
                        RequestPlace(
                            project = screen.project,
                            computer = request.mac,
                            onProject = { onIntent(AnswerIntent.OpenProjects) },
                        )
                    } else {
                        RequestOutcome(request = request, onAgent = onAgent)
                    }
                } else if (screen.isLoaded) {
                    PeopleLine(text = stringResource(Res.string.people_request_gone))
                }
            }
            if (request?.state == PersonRequestState.Asks) {
                AnswerBar(isSending = screen.isSending, onIntent = onIntent)
            }
        }
    }
    if (request != null && screen.isChoosing) {
        ProjectMenu(
            projects = screen.projects,
            path = screen.path,
            onChoose = { path -> onIntent(AnswerIntent.ChooseProject(path = path)) },
            onDismiss = { onIntent(AnswerIntent.CloseProjects) },
        )
    }
    if (request != null && screen.isAskingAlways) {
        AlwaysSheet(
            person = request.person,
            command = request.command,
            onAllow = { onIntent(AnswerIntent.AllowAlways) },
            onDismiss = { onIntent(AnswerIntent.CancelAlways) },
        )
    }
}

@Composable
private fun AnswerBar(
    isSending: Boolean,
    onIntent: (AnswerIntent) -> Unit,
) {
    fun unlessSending(intent: AnswerIntent): () -> Unit {
        return {
            if (!isSending) {
                onIntent(intent)
            }
        }
    }
    OtActionBar(
        actions = listOf(
            OtAction(
                label = stringResource(Res.string.people_allow_once),
                emphasis = OtEmphasis.Primary,
                onClick = unlessSending(AnswerIntent.AllowOnce),
            ),
            OtAction(
                label = stringResource(Res.string.people_always),
                emphasis = OtEmphasis.Secondary,
                onClick = unlessSending(AnswerIntent.AskAlways),
            ),
            OtAction(
                label = stringResource(Res.string.people_no),
                emphasis = OtEmphasis.Secondary,
                onClick = unlessSending(AnswerIntent.Refuse),
            ),
        ),
        modifier = Modifier.background(OtTheme.colors.background01).navigationBarsPadding(),
    )
}

@DsPreview
@Composable
private fun Preview() {
    AnswerContent(
        state = rememberUpdatedState(AnswerState(isLoaded = true, request = PreviewRequest)),
        onIntent = {},
        onAgent = { _, _ -> },
        onBack = {},
    )
}
