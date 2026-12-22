package io.thernal.otto.features.home.impl.presentation.components

import androidx.compose.runtime.Composable
import otto.features.home.impl.generated.resources.Res
import otto.features.home.impl.generated.resources.ago_days
import otto.features.home.impl.generated.resources.ago_hours
import otto.features.home.impl.generated.resources.ago_minutes
import otto.features.home.impl.generated.resources.ago_now
import io.thernal.otto.features.home.impl.presentation.model.Ago
import io.thernal.otto.features.home.impl.presentation.model.AgoUnit
import org.jetbrains.compose.resources.stringResource

/** How long ago, as a row's end says it: `now`, `12m`, `3h`, `2d`. */
@Composable
internal fun agoText(ago: Ago): String {
    return when (ago.unit) {
        AgoUnit.Now -> stringResource(Res.string.ago_now)
        AgoUnit.Minutes -> stringResource(Res.string.ago_minutes, ago.count)
        AgoUnit.Hours -> stringResource(Res.string.ago_hours, ago.count)
        AgoUnit.Days -> stringResource(Res.string.ago_days, ago.count)
    }
}
