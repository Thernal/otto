package io.thernal.otto.core.designsystem.components.ot.splash

import io.thernal.otto.core.designsystem.testing.PhoneShots
import kotlin.test.Test

/** The splash at its moments, for a look beside the design; see [PhoneShots]. */
class SplashShotTest {
    @Test
    fun `the splash at its moments`() {
        listOf(150, 320, 600, 760, 960, 1660, 3900).forEach { at ->
            PhoneShots().shoot("splash-$at") { OtSplashPicture(time = { at.toFloat() }) }
        }
    }
}
