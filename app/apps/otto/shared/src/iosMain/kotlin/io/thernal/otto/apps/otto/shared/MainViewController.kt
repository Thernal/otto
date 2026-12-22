package io.thernal.otto.apps.otto.shared

import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import io.thernal.otto.core.platform.api.data.PlatformContext
import platform.UIKit.UIViewController

/** One graph for the life of the process, its work started with it. */
private val graph: OttoGraph by lazy { createOttoGraph(PlatformContext()).also(::startAppWork) }

@Suppress("FunctionNaming") // Called from Swift as a factory.
fun MainViewController(): UIViewController {
    // The screens pad for the keyboard themselves (imePadding); Compose must not lift them as well.
    return ComposeUIViewController(configure = { onFocusBehavior = OnFocusBehavior.DoNothing }) { OttoApp(graph) }
}
