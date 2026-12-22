package io.thernal.otto.features.auth.impl.presentation.view.pair.mapper

import io.thernal.otto.features.auth.impl.presentation.view.pair.components.PairCodeFieldCallbacks
import io.thernal.otto.features.auth.impl.presentation.view.pair.components.PairNameFieldCallbacks
import io.thernal.otto.features.auth.impl.presentation.view.pair.contract.PairIntent
import androidx.compose.runtime.Composable

@Composable
internal fun ((PairIntent) -> Unit).toPairNameFieldCallbacks(): PairNameFieldCallbacks {
    return PairNameFieldCallbacks(onChange = { text -> this(PairIntent.ChangeName(text)) })
}

@Composable
internal fun ((PairIntent) -> Unit).toPairCodeFieldCallbacks(): PairCodeFieldCallbacks {
    return PairCodeFieldCallbacks(
        onChange = { text -> this(PairIntent.ChangeCode(text)) },
        onSubmit = { this(PairIntent.Submit) },
    )
}
