package io.thernal.otto.features.auth.impl.presentation.view.pair.components

import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_submit
import otto.features.auth.impl.generated.resources.auth_pair_waiting
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import org.jetbrains.compose.resources.stringResource

@Immutable
internal data class PairButtonState(
    val isPairing: Boolean,
)

/** While a claim waits for the Mac's answer the key is off and says so. */
@Composable
internal fun PairButton(
    state: State<PairButtonState>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPairing = state.value.isPairing
    val label = if (isPairing) {
        Res.string.auth_pair_waiting
    } else {
        Res.string.auth_pair_submit
    }

    DsButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = !isPairing,
    ) {
        DsText(text = stringResource(label))
    }
}

@DsPreview
@Composable
private fun Preview() {
    PairButton(state = rememberUpdatedState(PairButtonState(isPairing = false)), onClick = {})
}
