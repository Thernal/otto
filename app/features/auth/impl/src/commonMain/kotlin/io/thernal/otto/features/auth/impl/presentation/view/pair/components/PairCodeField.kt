package io.thernal.otto.features.auth.impl.presentation.view.pair.components

import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_code_hint
import otto.features.auth.impl.generated.resources.auth_pair_code_label
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.field.DsTextFieldKind
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.presentation.api.compose.state.select
import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.core.presentation.api.string.resolve
import org.jetbrains.compose.resources.stringResource

@Immutable
internal data class PairCodeFieldState(
    val code: String,
    val error: UiString?,
    val isEnabled: Boolean,
)

@Immutable
internal data class PairCodeFieldCallbacks(
    val onChange: (String) -> Unit,
    val onSubmit: () -> Unit,
)

/** The code as printed under the QR, or the QR's whole link pasted: case matters, so nothing is changed. */
@Composable
internal fun PairCodeField(
    state: State<PairCodeFieldState>,
    callbacks: PairCodeFieldCallbacks,
    modifier: Modifier = Modifier,
) {
    val field = state.value

    DsTextField(
        text = state.select { it.code },
        onChange = callbacks.onChange,
        modifier = modifier,
        label = stringResource(Res.string.auth_pair_code_label),
        hint = stringResource(Res.string.auth_pair_code_hint),
        error = field.error?.resolve(),
        kind = DsTextFieldKind.Path,
        enabled = field.isEnabled,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { callbacks.onSubmit() }),
    )
}

@DsPreview
@Composable
private fun Preview() {
    PairCodeField(
        state = rememberUpdatedState(PairCodeFieldState(code = "", error = null, isEnabled = true)),
        callbacks = PairCodeFieldCallbacks(onChange = {}, onSubmit = {}),
    )
}
