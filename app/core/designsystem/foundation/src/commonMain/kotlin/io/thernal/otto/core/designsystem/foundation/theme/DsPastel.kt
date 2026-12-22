package io.thernal.otto.core.designsystem.foundation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import io.thernal.otto.core.designsystem.foundation.color.LocalDsColors
import io.thernal.otto.core.designsystem.foundation.color.onPastel

/** What [content] draws reads a pastel's inks; the pastel's own fill and shadow are drawn outside it. */
@Composable
fun DsPastel(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        value = LocalDsColors provides LocalDsColors.current.onPastel(),
        content = content,
    )
}
