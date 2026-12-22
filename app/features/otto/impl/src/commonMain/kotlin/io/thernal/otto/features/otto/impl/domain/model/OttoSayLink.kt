package io.thernal.otto.features.otto.impl.domain.model

/** A link at a title's end; [route] is where it lands. */
data class OttoSayLink(
    val label: String,
    val route: String,
)
