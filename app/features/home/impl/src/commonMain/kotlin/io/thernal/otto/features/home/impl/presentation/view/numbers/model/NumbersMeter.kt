package io.thernal.otto.features.home.impl.presentation.view.numbers.model

import androidx.compose.runtime.Immutable

/** One meter: what it measures, how full, its value ([amount] of [whole]) and what its end says (when it resets). */
@Immutable
data class NumbersMeter(
    val name: NumbersMeterName,
    val percent: Int,
    val amount: String,
    val whole: String? = null,
    val end: String? = null,
)
