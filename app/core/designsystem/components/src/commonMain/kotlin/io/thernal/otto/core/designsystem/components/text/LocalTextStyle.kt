package io.thernal.otto.core.designsystem.components.text

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle

/** The style a container gives the text inside it; `null` is the theme's body. */
val LocalTextStyle = staticCompositionLocalOf<TextStyle?> { null }
