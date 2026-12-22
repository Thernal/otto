package io.thernal.otto.features.otto.impl.domain.model

/** A plain key at a message's end; [isPick] marks Otto's. */
data class OttoSayKey(
    val label: String,
    val command: OttoSayCommand,
    val isPick: Boolean,
)
