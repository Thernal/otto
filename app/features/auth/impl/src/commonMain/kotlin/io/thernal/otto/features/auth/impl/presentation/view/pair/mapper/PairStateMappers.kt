package io.thernal.otto.features.auth.impl.presentation.view.pair.mapper

import io.thernal.otto.features.auth.impl.presentation.view.pair.components.PairButtonState
import io.thernal.otto.features.auth.impl.presentation.view.pair.components.PairCodeFieldState
import io.thernal.otto.features.auth.impl.presentation.view.pair.components.PairNameFieldState
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import io.thernal.otto.core.presentation.api.compose.state.select

@Composable
internal fun State<PairState>.toPairNameFieldState(): State<PairNameFieldState> {
    return select { screen ->
        PairNameFieldState(name = screen.name, error = screen.nameError, isEnabled = !screen.isPairing)
    }
}

@Composable
internal fun State<PairState>.toPairCodeFieldState(): State<PairCodeFieldState> {
    return select { screen ->
        PairCodeFieldState(code = screen.code, error = screen.codeError, isEnabled = !screen.isPairing)
    }
}

@Composable
internal fun State<PairState>.toPairButtonState(): State<PairButtonState> {
    return select { screen -> PairButtonState(isPairing = screen.isPairing) }
}
