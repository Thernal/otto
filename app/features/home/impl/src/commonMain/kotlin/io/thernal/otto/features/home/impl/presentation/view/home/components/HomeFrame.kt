package io.thernal.otto.features.home.impl.presentation.view.home.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * A place over the [bar], which never leaves their layout: the place sits on it and consumes its height — the system's
 * navigation under it included — as an inset, so the place's own field pads only for the keyboard past the bar.
 */
@Composable
internal fun HomeFrame(
    bar: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    place: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(0.dp) }

    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .consumeWindowInsets(PaddingValues(bottom = barHeight))
                .imePadding(),
        ) {
            place()
        }
        bar(Modifier.onSizeChanged { size -> barHeight = with(density) { size.height.toDp() } })
    }
}
