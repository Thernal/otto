package io.thernal.otto.core.designsystem.components.button.emphasis

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis

/** The signal: the answer, the one action of a screen. */
val DsButtonEmphasis.Companion.primary: DsButtonEmphasis
    @Composable get() {
        return DsButtonEmphasis(
            background = MaterialTheme.colorScheme.primary,
            content = MaterialTheme.colorScheme.onPrimary,
            border = Color.Transparent,
            pressed = MaterialTheme.colorScheme.primary,
            isFlat = false,
            isUnderlined = false,
        )
    }
