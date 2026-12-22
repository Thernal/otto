package io.thernal.otto.core.designsystem.overlay.impl.presentation.tooltip

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import io.thernal.otto.core.designsystem.overlay.api.presentation.host.OverlayLayerPlugin
import io.thernal.otto.core.designsystem.overlay.impl.presentation.modal.OverlayStackEntryController

internal val LocalTooltipController = staticCompositionLocalOf<OverlayStackEntryController<TooltipEntry>> {
    error("No TooltipPlugin: wrap the app in OverlayHost.")
}

/** Draws `OverlayTooltip` balloons next to their anchors. */
class TooltipPlugin : OverlayLayerPlugin {
    override val key: String = "tooltip"

    @Composable
    override fun Provide(content: @Composable () -> Unit) {
        val controller = remember { OverlayStackEntryController<TooltipEntry>() }

        CompositionLocalProvider(LocalTooltipController provides controller) {
            content()
        }
    }

    @Composable
    override fun BoxScope.Render() {
        val controller = LocalTooltipController.current
        val topEntry by remember(controller) {
            derivedStateOf { controller.topEntry }
        }

        topEntry?.let { entry ->
            TooltipHost(entry = entry)
        }
    }
}
