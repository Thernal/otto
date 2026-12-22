package io.thernal.otto.features.home.impl.presentation.view.numbers.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.model.Ago
import kotlinx.collections.immutable.ImmutableList

/** A computer's or an account's meters under its name; a computer's build, or since when it is offline. */
@Immutable
data class NumbersGroup(
    val key: String,
    val name: String,
    val meters: ImmutableList<NumbersMeter>,
    val building: String? = null,
    val offlineSince: Ago? = null,
)
