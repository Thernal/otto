package io.thernal.otto.core.designsystem.components.button.emphasis

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis

val DsButtonEmphasis.Companion.quiet: DsButtonEmphasis
    @Composable get() {
        return DsButtonEmphasis(
            background = Color.Transparent,
            content = MaterialTheme.colorScheme.primary,
            border = Color.Transparent,
            pressed = Color.Transparent,
            isFlat = true,
            isUnderlined = false,
        )
    }
