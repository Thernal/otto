package io.thernal.otto.features.auth.impl.presentation.view

import androidx.compose.runtime.rememberUpdatedState
import io.thernal.otto.core.designsystem.testing.PhoneShots
import io.thernal.otto.features.auth.impl.presentation.view.notify.NotifyContent
import io.thernal.otto.features.auth.impl.presentation.view.pair.PairContent
import io.thernal.otto.features.auth.impl.presentation.view.pair.preview.PairStatePreviewProvider
import io.thernal.otto.features.auth.impl.presentation.view.signin.SignInContent
import io.thernal.otto.features.auth.impl.presentation.view.signin.preview.SignInStatePreviewProvider
import kotlin.test.Test

/** The first open's screens as a phone draws them, for a look beside the design; see [PhoneShots]. */
class AuthShotTest {
    private val shots = PhoneShots()

    @Test
    fun `the first open`() {
        shots.shoot("signin") {
            SignInContent(state = rememberUpdatedState(SignInStatePreviewProvider().values.first()), onIntent = {})
        }
        shots.shoot("pair") {
            PairContent(
                state = rememberUpdatedState(PairStatePreviewProvider().values.first()),
                onIntent = {},
                isAgain = false,
                onBack = {},
            )
        }
        shots.shoot("notify") { NotifyContent(onIntent = {}) }
    }
}
