package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.new_agent_message
import otto.features.sessions.impl.generated.resources.new_agent_start
import otto.features.sessions.impl.generated.resources.new_agent_starting

/** What the agent is to do, with the page's room for it; it may stay empty. */
@Composable
internal fun NewAgentInput(
    draft: State<String>,
    onDraft: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    DsTextField(
        text = draft,
        onChange = onDraft,
        modifier = modifier.padding(horizontal = DsTheme.space.gutter),
        placeholder = stringResource(Res.string.new_agent_message),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        maxLines = Int.MAX_VALUE,
    )
}

/** Starts the agent; the page's one loud button. */
@Composable
internal fun NewAgentStart(
    state: State<NewAgentInputState>,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val input = state.value
    OtButton(
        label = stringResource(
            if (input.isStarting) {
                Res.string.new_agent_starting
            } else {
                Res.string.new_agent_start
            },
        ),
        onClick = onStart,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DsTheme.space.gutter, vertical = DsTheme.space.space8),
        emphasis = OtEmphasis.Primary,
        enabled = input.canStart,
    )
}

@DsPreview
@Composable
private fun Preview() {
    NewAgentStart(state = rememberUpdatedState(NewAgentInputState(canStart = true, isStarting = false)), onStart = {})
}
