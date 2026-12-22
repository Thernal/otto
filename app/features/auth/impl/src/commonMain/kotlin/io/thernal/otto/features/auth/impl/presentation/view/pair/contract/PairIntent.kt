package io.thernal.otto.features.auth.impl.presentation.view.pair.contract

sealed interface PairIntent {
    data class ChangeCode(
        val text: String,
    ) : PairIntent

    data class ChangeName(
        val text: String,
    ) : PairIntent

    data object Submit : PairIntent

    data class Scan(
        val text: String,
    ) : PairIntent

    data object Back : PairIntent
}
