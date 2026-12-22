package io.thernal.otto.core.designsystem.components.quote.preview

internal data class DsQuotePreview(
    val caption: String,
    val text: String,
    val huePlace: Int? = null,
    val maxLines: Int = 1,
    val isInBubble: Boolean = false,
)
