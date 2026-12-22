package io.thernal.otto.features.home.impl.presentation.view.numbers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.home_tab_numbers
import otto.features.home.impl.generated.resources.home_tab_settings
import otto.features.home.impl.generated.resources.numbers_claude
import otto.features.home.impl.generated.resources.numbers_computers
import otto.features.home.impl.generated.resources.numbers_resets
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtHeading
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.home.impl.presentation.view.numbers.components.NumbersGroupMeters
import io.thernal.otto.features.home.impl.presentation.view.numbers.contract.NumbersState
import org.jetbrains.compose.resources.stringResource

/** Each computer's meters, then each account's; the settings key at the top, until the design draws them. */
@Composable
internal fun NumbersContent(
    state: State<NumbersState>,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().background(OtTheme.colors.background02)) {
        OtAppBar(
            title = stringResource(Res.string.home_tab_numbers),
            end = {
                OtIconButton(
                    icon = Lucide.Settings,
                    label = stringResource(Res.string.home_tab_settings),
                    onClick = onSettings,
                )
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OtSpace.s16, vertical = OtSpace.s12),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s16),
        ) {
            val screen = state.value
            OtHeading(text = stringResource(Res.string.numbers_computers))
            screen.computers.forEach { computer -> NumbersGroupMeters(group = computer) }
            if (screen.accounts.isNotEmpty()) {
                OtHeading(
                    text = stringResource(Res.string.numbers_claude),
                    end = stringResource(Res.string.numbers_resets),
                    modifier = Modifier.padding(top = OtSpace.s8),
                )
                screen.accounts.forEach { account -> NumbersGroupMeters(group = account) }
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    NumbersContent(state = rememberUpdatedState(NumbersState()), onSettings = {})
}
