package io.thernal.otto.features.auth.impl.presentation.view.pair.preview

import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairState
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_pair_code_invalid
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.core.presentation.api.string.ui

internal class PairStatePreviewProvider : PreviewParameterProvider<PairState> {
    override val values: Sequence<PairState> = sequenceOf(
        PairState(),
        PairState(code = "K7Q4XP", codeError = Res.string.auth_pair_code_invalid.ui()),
        PairState(code = "q3xV9mZr0bTk2LwYp8nHcA", isPairing = true),
    )
}
