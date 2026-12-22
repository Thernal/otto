package io.thernal.otto.core.navigation.api.presentation.argument

import androidx.compose.runtime.staticCompositionLocalOf

/** The application's [NavigationArguments], contributed by `wiring` and installed at the root. */
val LocalNavigationArguments = staticCompositionLocalOf<NavigationArguments> { NoOpNavigationArguments }

/** Holds nothing, so a screen composed outside the app graph — a preview — still composes. */
private object NoOpNavigationArguments : NavigationArguments {
    override fun <T : Any> put(
        key: ArgumentKey<T>,
        value: T,
        scope: ArgumentScope,
    ) {
        // Intentionally empty: a preview has no flow to carry a value across.
    }

    override fun <T : Any> get(key: ArgumentKey<T>): T? {
        return null
    }

    override fun remove(key: ArgumentKey<*>) {
        // Intentionally empty: nothing was ever put.
    }
}
