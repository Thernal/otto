package io.thernal.otto.core.designsystem.components.button.emphasis

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis

val DsButtonEmphasis.Companion.secondary: DsButtonEmphasis
    @Composable get() {
        return DsButtonEmphasis(
            background = MaterialTheme.colorScheme.secondaryContainer,
            content = MaterialTheme.colorScheme.onSecondaryContainer,
            border = Color.Transparent,
            pressed = MaterialTheme.colorScheme.secondaryContainer,
            isFlat = false,
            isUnderlined = false,
        )
    }
