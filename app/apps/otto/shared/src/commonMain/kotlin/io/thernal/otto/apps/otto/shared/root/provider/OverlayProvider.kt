package io.thernal.otto.apps.otto.shared.root.provider

import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.overlay.api.presentation.host.OverlayHost
import io.thernal.otto.core.designsystem.overlay.api.presentation.theme.OverlayTheme

/** overlay-kit with the design system's looks ([appOverlayStyles]); inside the theme, so they follow it. */
@Composable
internal fun OverlayProvider(content: @Composable () -> Unit) {
    OverlayTheme(styles = appOverlayStyles()) {
        OverlayHost(content = content)
    }
}
