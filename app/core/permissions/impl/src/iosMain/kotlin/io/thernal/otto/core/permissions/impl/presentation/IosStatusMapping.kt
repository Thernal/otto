package io.thernal.otto.core.permissions.impl.presentation

import io.thernal.otto.core.permissions.api.domain.PermissionStatus
import platform.AVFoundation.AVAuthorizationStatus
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusDenied
import platform.AVFoundation.AVAuthorizationStatusRestricted
import platform.CoreLocation.CLAuthorizationStatus
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.Photos.PHAuthorizationStatus
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusDenied
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHAuthorizationStatusRestricted
import platform.UserNotifications.UNAuthorizationStatus
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional

internal fun avStatus(status: AVAuthorizationStatus): PermissionStatus {
    return when (status) {
        AVAuthorizationStatusAuthorized -> PermissionStatus.Granted
        AVAuthorizationStatusDenied -> PermissionStatus.Denied
        AVAuthorizationStatusRestricted -> PermissionStatus.Restricted
        else -> PermissionStatus.NotDetermined
    }
}

internal fun photoStatus(status: PHAuthorizationStatus): PermissionStatus {
    return when (status) {
        PHAuthorizationStatusAuthorized -> PermissionStatus.Granted
        PHAuthorizationStatusLimited -> PermissionStatus.Limited
        PHAuthorizationStatusDenied -> PermissionStatus.Denied
        PHAuthorizationStatusRestricted -> PermissionStatus.Restricted
        else -> PermissionStatus.NotDetermined
    }
}

/** Provisional and ephemeral authorisations deliver notifications, so they count as granted. */
internal fun notificationStatus(status: UNAuthorizationStatus): PermissionStatus {
    return when (status) {
        UNAuthorizationStatusAuthorized,
        UNAuthorizationStatusProvisional,
        UNAuthorizationStatusEphemeral,
        -> PermissionStatus.Granted

        UNAuthorizationStatusDenied -> PermissionStatus.Denied

        else -> PermissionStatus.NotDetermined
    }
}

/**
 * [isAlways]: the background permission, for which When In Use is the step before — still to be asked
 * until the one-time upgrade prompt has been ([isUpgradeAsked]), refused after it.
 */
internal fun locationStatus(
    status: CLAuthorizationStatus,
    isAlways: Boolean,
    isUpgradeAsked: Boolean,
): PermissionStatus {
    return when (status) {
        kCLAuthorizationStatusAuthorizedAlways -> PermissionStatus.Granted

        kCLAuthorizationStatusAuthorizedWhenInUse -> when {
            !isAlways -> PermissionStatus.Granted
            isUpgradeAsked -> PermissionStatus.Denied
            else -> PermissionStatus.NotDetermined
        }

        kCLAuthorizationStatusDenied -> PermissionStatus.Denied

        kCLAuthorizationStatusRestricted -> PermissionStatus.Restricted

        else -> PermissionStatus.NotDetermined
    }
}
