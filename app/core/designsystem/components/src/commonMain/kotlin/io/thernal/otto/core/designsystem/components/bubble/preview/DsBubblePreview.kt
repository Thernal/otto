package io.thernal.otto.core.designsystem.components.bubble.preview

internal data class DsBubblePreview(
    val text: String,
    val time: String,
    val isOwner: Boolean = false,
    val task: String? = null,
    val huePlace: Int? = null,
    val isMarkdown: Boolean = false,
    val dismiss: String? = null,
    val go: String? = null,
)
