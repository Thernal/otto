package io.thernal.otto.features.settings.impl.presentation.view.settings

import androidx.compose.runtime.rememberUpdatedState
import io.thernal.otto.core.designsystem.testing.PhoneShots
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsState
import kotlin.test.Test

/** Settings as a phone draws it, for a look beside the design; see [PhoneShots]. */
class SettingsShotTest {
    @Test
    fun `the settings`() {
        PhoneShots().shoot("settings") {
            SettingsContent(state = rememberUpdatedState(SettingsState()), onIntent = {})
        }
    }
}
