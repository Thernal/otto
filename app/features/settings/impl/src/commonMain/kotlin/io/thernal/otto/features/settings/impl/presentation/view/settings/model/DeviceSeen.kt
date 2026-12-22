package io.thernal.otto.features.settings.impl.presentation.view.settings.model

import androidx.compose.runtime.Immutable

/** When a device was last heard from, in the coarsest unit that is not zero. */
@Immutable
sealed interface DeviceSeen {
    data object Online : DeviceSeen

    data class Minutes(val count: Int) : DeviceSeen

    data class Hours(val count: Int) : DeviceSeen

    data class Days(val count: Int) : DeviceSeen
}
