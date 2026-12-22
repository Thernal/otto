package io.thernal.otto.features.commands.api.presentation.check

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** iOS signs no commands yet; LocalAuthentication comes with its signing. */
@Composable
actual fun rememberUserCheck(): UserCheck {
    return remember { UserCheck { _, _ -> true } }
}
