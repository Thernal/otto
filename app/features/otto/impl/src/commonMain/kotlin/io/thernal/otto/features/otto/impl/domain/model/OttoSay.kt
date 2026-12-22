package io.thernal.otto.features.otto.impl.domain.model

/** A message as a title with its description: [glyph] before the title, else [icon]; [body] folded unless [isOpen]. */
data class OttoSay(
    val title: String,
    val body: String?,
    val glyph: OttoGlyph?,
    val icon: String?,
    val isOpen: Boolean,
    val link: OttoSayLink?,
    val keys: List<OttoSayKey>,
)
