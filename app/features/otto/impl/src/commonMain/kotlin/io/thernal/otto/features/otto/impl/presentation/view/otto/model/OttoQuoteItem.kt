package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable

/** A quoted message: who wrote it and the [text] quoted. */
@Immutable
data class OttoQuoteItem(
    val messageId: String,
    val author: OttoQuoteAuthor,
    val text: String,
)
