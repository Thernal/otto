package io.thernal.otto.features.home.impl.presentation.view.waiting.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingAsk
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingLook
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** [sending] are the asks whose answer is on its way: their keys rest. */
@Immutable
data class WaitingState(
    val isLoaded: Boolean = false,
    val asks: ImmutableList<WaitingAsk> = persistentListOf(),
    val looks: ImmutableList<WaitingLook> = persistentListOf(),
    val sending: ImmutableList<String> = persistentListOf(),
)
