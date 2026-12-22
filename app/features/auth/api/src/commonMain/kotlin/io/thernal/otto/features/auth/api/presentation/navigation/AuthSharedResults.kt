package io.thernal.otto.features.auth.api.presentation.navigation

import io.thernal.otto.core.navigation.api.presentation.result.resultKey

/**
 * What the pairing screen opened by [AuthSharedRoute.PairAgain] hands back when its camera reads a desktop's
 * `otto://add?…` link instead of a computer's pairing: the link's text, for the screen that opened it.
 */
object AuthSharedResults {
    val AddDeviceLink = resultKey<String>("auth_add_device_link")
}
