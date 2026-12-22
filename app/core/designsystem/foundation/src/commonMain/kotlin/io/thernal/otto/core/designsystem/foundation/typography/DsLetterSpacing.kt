package io.thernal.otto.core.designsystem.foundation.typography

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em

/** The system font's own spacing everywhere; [code] spaces a one-time code's digits. */
@Immutable
data class DsLetterSpacing(
    val caps: TextUnit = 0.em,
    val key: TextUnit = 0.em,
    val code: TextUnit = 0.3.em,
)
