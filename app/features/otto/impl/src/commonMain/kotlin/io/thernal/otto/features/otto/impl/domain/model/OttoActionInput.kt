package io.thernal.otto.features.otto.impl.domain.model

/** A question on the card; [options] only for a choice. */
data class OttoActionInput(
    val id: String,
    val label: String,
    val kind: OttoActionInputKind,
    val placeholder: String?,
    val options: List<String>,
)
