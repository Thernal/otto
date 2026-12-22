package io.thernal.otto.features.commands.api.presentation.check

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * The desktop is the computer the daemon runs on, signed in as its owner: its commands go to the daemon's own
 * socket and are not signed, so there is nothing to confirm.
 */
@Composable
actual fun rememberUserCheck(): UserCheck {
    return remember { UserCheck { _, _ -> true } }
}
