package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.otto.impl.domain.model.OttoSayCommand

/** A key at a message's end, which sends [command]; [isPick] marks Otto's. */
@Immutable
data class OttoSayKeyItem(
    val label: String,
    val command: OttoSayCommand,
    val isPick: Boolean,
)
