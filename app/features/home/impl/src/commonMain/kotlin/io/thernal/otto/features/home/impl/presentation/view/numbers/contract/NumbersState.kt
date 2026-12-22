package io.thernal.otto.features.home.impl.presentation.view.numbers.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersGroup
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class NumbersState(
    val computers: ImmutableList<NumbersGroup> = persistentListOf(),
    val accounts: ImmutableList<NumbersGroup> = persistentListOf(),
)
