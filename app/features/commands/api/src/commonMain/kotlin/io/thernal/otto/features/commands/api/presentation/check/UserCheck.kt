package io.thernal.otto.features.commands.api.presentation.check

import androidx.compose.runtime.Composable

/** Whether the phone's owner holds it: biometrics, else the screen lock. */
fun interface UserCheck {
    /** `true` once confirmed, or on a phone with no lock to confirm with; `false` when cancelled or failed. */
    suspend fun confirm(
        title: String,
        subtitle: String,
    ): Boolean
}

@Composable
expect fun rememberUserCheck(): UserCheck
