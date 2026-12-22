package io.thernal.otto.features.otto.impl.domain.model

/** The command a key signs and sends, to the computer [macId]. */
data class OttoSayCommand(
    val name: String,
    val macId: String,
    val args: Map<String, String>,
)
