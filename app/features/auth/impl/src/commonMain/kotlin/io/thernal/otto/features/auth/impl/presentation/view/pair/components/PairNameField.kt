package io.thernal.otto.features.auth.impl.presentation.view.pair.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_name_hint
import otto.features.auth.impl.generated.resources.auth_pair_name_label
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.presentation.api.compose.state.select
import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.core.presentation.api.string.resolve
import org.jetbrains.compose.resources.stringResource

@Immutable
internal data class PairNameFieldState(
    val name: String,
    val error: UiString?,
    val isEnabled: Boolean,
)

@Immutable
internal data class PairNameFieldCallbacks(
    val onChange: (String) -> Unit,
)

/** This phone's name, prefilled with a default one; the owner may type another before the pairing. */
@Composable
internal fun PairNameField(
    state: State<PairNameFieldState>,
    callbacks: PairNameFieldCallbacks,
    modifier: Modifier = Modifier,
) {
    val field = state.value

    DsTextField(
        text = state.select { it.name },
        onChange = callbacks.onChange,
        modifier = modifier,
        label = stringResource(Res.string.auth_pair_name_label),
        hint = stringResource(Res.string.auth_pair_name_hint),
        error = field.error?.resolve(),
        enabled = field.isEnabled,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
}

@DsPreview
@Composable
private fun Preview() {
    PairNameField(
        state = rememberUpdatedState(PairNameFieldState(name = "Quiet Heron", error = null, isEnabled = true)),
        callbacks = PairNameFieldCallbacks(onChange = {}),
    )
}
