package io.thernal.otto.apps.otto.android

import android.content.Intent
import android.content.res.Resources
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import io.thernal.otto.apps.otto.shared.OttoApp
import io.thernal.otto.apps.otto.shared.OttoGraph
import io.thernal.otto.apps.otto.shared.OttoLook
import io.thernal.otto.apps.otto.shared.OttoSplash
import io.thernal.otto.core.firebase.messaging.impl.data.PushIntents
import io.thernal.otto.core.navigation.api.domain.DeepLinkSource
import io.thernal.otto.core.navigation.api.presentation.deeplink.publish
import io.thernal.otto.core.storage.api.data.ThemeMode

/** A `FragmentActivity`, so the system's biometric prompt can show on it. */
class MainActivity : FragmentActivity() {
    private val graph: OttoGraph
        get() {
            return (application as OttoApplication).graph
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // The bottom bar draws its own surface down behind three-button navigation: no system scrim over it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // The app's first frame is the launch screen's ground: nothing to fade between them.
            splashScreen.setOnExitAnimationListener { view -> view.remove() }
        }
        // First creation only: a recreated activity must not deliver the same tap again.
        val isFirst = savedInstanceState == null
        val isOpenedForSomething = isFirst && deliver(intent)
        val splash = when {
            !isFirst || isOpenedForSomething || isOpened -> OttoSplash.None
            isMotionOff() -> OttoSplash.Still
            else -> OttoSplash.Moving
        }
        isOpened = true
        setContent {
            OttoApp(
                graph = graph,
                splash = splash,
                onLook = { look -> dress(look) },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deliver(intent)
    }

    /** Hands a tapped notification over; whether there was one. */
    private fun deliver(intent: Intent): Boolean {
        val isPush = PushIntents.handle(intent)
        val isLink = graph.deepLinkIngress.publish(intent = intent, source = DeepLinkSource.PUSH_NOTIFICATION)
        return isPush || isLink
    }

    /** The owner turned the phone's animations off. */
    private fun isMotionOff(): Boolean {
        return Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }

    /** The bars' signs read on the app's own theme, which may not be the phone's; the next launch starts in it too. */
    private fun dress(look: OttoLook) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val isLight = !look.isDark && !look.isSplashShown
        bars.isAppearanceLightStatusBars = isLight
        bars.isAppearanceLightNavigationBars = isLight
        if (!look.isSplashShown) {
            // The launch screen's ground would show behind the keyboard as it comes.
            window.setBackgroundDrawable(look.ground.toArgb().toDrawable())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setSplashScreenTheme(
                when (look.mode) {
                    ThemeMode.System -> Resources.ID_NULL
                    ThemeMode.Light -> R.style.Theme_Otto_Light
                    ThemeMode.Dark -> R.style.Theme_Otto_Dark
                },
            )
        }
    }

    private companion object {
        /** The app was opened since its process started: it comes back without its splash. */
        var isOpened = false
    }
}
