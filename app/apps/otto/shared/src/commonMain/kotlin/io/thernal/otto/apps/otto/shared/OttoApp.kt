package io.thernal.otto.apps.otto.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import io.thernal.console.ui.ConsoleProvider
import io.thernal.otto.apps.otto.shared.root.RootView
import io.thernal.otto.core.designsystem.components.ot.splash.OtSplash
import io.thernal.otto.core.designsystem.foundation.ot.OtDevice
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtThemeProvider
import io.thernal.otto.core.presentation.api.composition.locals.ContributedLocals
import io.thernal.otto.core.storage.api.data.ThemeMode
import io.thernal.otto.core.storage.api.data.ThemeSettings

/**
 * The app, its [splash] over it until it was seen and the first screen is drawn. [onLook] tells the platform how the app
 * looks now, for the bars and the window behind it. The console is outermost, so its panel opens over every screen and
 * overlay; a no-op in production.
 */
@Composable
fun OttoApp(
    graph: OttoGraph,
    splash: OttoSplash = OttoSplash.None,
    onLook: (OttoLook) -> Unit = {},
) {
    ConsoleProvider {
        CompositionLocalProvider(LocalMetroViewModelFactory provides graph.metroViewModelFactory) {
            ContributedLocals(values = graph.providedValues) {
                val theme by graph.themePreferences.observe().collectAsState(initial = null)
                val mode = (theme ?: ThemeSettings()).mode
                val isDark = when (mode) {
                    ThemeMode.System -> isSystemInDarkTheme()
                    ThemeMode.Light -> false
                    ThemeMode.Dark -> true
                }
                var isSplashShown by remember { mutableStateOf(splash != OttoSplash.None) }
                var isDrawn by remember { mutableStateOf(false) }
                OtThemeProvider(isDark = isDark, device = OtDevice.Phone) {
                    val look = OttoLook(
                        mode = mode,
                        isDark = isDark,
                        isSplashShown = isSplashShown,
                        ground = OtTheme.colors.background02,
                    )
                    val currentOnLook by rememberUpdatedState(onLook)
                    LaunchedEffect(look, theme != null) {
                        if (theme != null) {
                            currentOnLook(look)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(OtTheme.colors.background02),
                    ) {
                        // On its side the phone has its camera and its buttons at the edges.
                        Box(
                            modifier = Modifier.windowInsetsPadding(
                                WindowInsets.systemBars.union(WindowInsets.displayCutout)
                                    .only(WindowInsetsSides.Horizontal),
                            ),
                        ) {
                            RootView(graphProviders = graph.graphProviders)
                        }
                        LaunchedEffect(Unit) {
                            // The second frame: the first one is on the screen.
                            repeat(2) { withFrameMillis {} }
                            isDrawn = true
                        }
                        if (isSplashShown) {
                            OtSplash(
                                isReady = isDrawn && theme != null,
                                isStill = splash == OttoSplash.Still,
                                onDone = { isSplashShown = false },
                            )
                        }
                    }
                }
            }
        }
    }
}
