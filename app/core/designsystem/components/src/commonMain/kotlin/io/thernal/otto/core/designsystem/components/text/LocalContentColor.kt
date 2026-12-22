package io.thernal.otto.core.designsystem.components.text

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The colour a container gives the text and icons inside it; `Unspecified` is the theme's `content01`. */
val LocalContentColor = staticCompositionLocalOf { Color.Unspecified }
