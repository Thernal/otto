package io.thernal.otto.desktop.home

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtKeyHintPlugin
import io.thernal.otto.core.designsystem.components.ot.OtKeyHints
import io.thernal.otto.core.designsystem.components.ot.otOverlayStyles
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.LocalDropdownRenderer
import io.thernal.otto.core.designsystem.overlay.api.presentation.host.OverlayHost
import io.thernal.otto.core.designsystem.overlay.api.presentation.theme.OverlayTheme
import io.thernal.otto.core.designsystem.overlay.impl.presentation.dropdown.DropdownRendererImpl
import io.thernal.otto.core.designsystem.overlay.impl.presentation.host.LocalOverlayModalController
import io.thernal.otto.core.designsystem.overlay.impl.presentation.host.overlayRenderers

/**
 * overlay-kit at the window's root: its renderers, the calm design's styles and the host that draws every menu,
 * dialog and tooltip in the window's own tree — over the terminals, which interop blending lets it do. An open menu
 * or dialog covers the terminals for the mouse too ([SwingCover]); [isCovered] says that something the window draws
 * over the whole of this does.
 */
@Composable
fun DeskOverlays(
    isCovered: Boolean = false,
    content: @Composable () -> Unit,
) {
    val renderers = remember {
        overlayRenderers() + (LocalDropdownRenderer provides CoveringDropdownRenderer(DropdownRendererImpl()))
    }
    val cover = remember { SwingCover() }
    val keyHints = remember { listOf(OtKeyHintPlugin(OtKeyHints())) }
    CompositionLocalProvider(*renderers.toTypedArray(), LocalSwingCover provides cover) {
        OverlayTheme(styles = otOverlayStyles()) {
            OverlayHost(modifier = Modifier.fillMaxSize(), extraPlugins = keyHints) {
                if (isCovered || LocalOverlayModalController.current.isModalOpen) {
                    CoverSwing()
                }
                content()
            }
        }
    }
}
