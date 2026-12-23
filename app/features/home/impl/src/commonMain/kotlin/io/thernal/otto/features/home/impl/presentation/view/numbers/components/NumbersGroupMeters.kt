package io.thernal.otto.features.home.impl.presentation.view.numbers.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.numbers_agents
import otto.features.home.impl.generated.resources.numbers_cpu
import otto.features.home.impl.generated.resources.numbers_five_hours
import otto.features.home.impl.generated.resources.numbers_memory
import otto.features.home.impl.generated.resources.numbers_of
import otto.features.home.impl.generated.resources.numbers_offline
import otto.features.home.impl.generated.resources.numbers_storage
import otto.features.home.impl.generated.resources.numbers_today
import otto.features.home.impl.generated.resources.numbers_week
import com.composables.icons.lucide.Hammer
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtMeter
import io.thernal.otto.core.designsystem.components.ot.OtMeterGroup
import io.thernal.otto.core.designsystem.components.ot.OtMeterNote
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.features.home.impl.presentation.components.agoText
import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersGroup
import io.thernal.otto.features.home.impl.presentation.view.numbers.model.NumbersMeterName
import org.jetbrains.compose.resources.stringResource

/** A computer's or an account's meters under its name. */
@Composable
internal fun NumbersGroupMeters(
    group: NumbersGroup,
    modifier: Modifier = Modifier,
) {
    OtMeterGroup(title = group.name, modifier = modifier) {
        val offline = group.offlineSince
        if (offline != null) {
            BasicText(
                text = stringResource(Res.string.numbers_offline, agoText(offline)),
                style = OtTheme.type.small.copy(color = OtTheme.colors.content05),
            )
            return@OtMeterGroup
        }
        group.meters.forEach { meter ->
            OtMeter(
                name = stringResource(
                    when (meter.name) {
                        NumbersMeterName.Cpu -> Res.string.numbers_cpu
                        NumbersMeterName.Storage -> Res.string.numbers_storage
                        NumbersMeterName.Memory -> Res.string.numbers_memory
                        NumbersMeterName.Agents -> Res.string.numbers_agents
                        NumbersMeterName.FiveHours -> Res.string.numbers_five_hours
                        NumbersMeterName.Week -> Res.string.numbers_week
                        NumbersMeterName.Today -> Res.string.numbers_today
                    },
                ),
                percent = meter.percent,
                value = meter.whole?.let { whole ->
                    stringResource(
                        Res.string.numbers_of,
                        meter.amount,
                        whole,
                    )
                } ?: meter.amount,
                end = meter.end,
                isNarrow = meter.end != null,
            )
        }
        group.building?.let { building -> OtMeterNote(text = building, icon = Lucide.Hammer) }
    }
}
