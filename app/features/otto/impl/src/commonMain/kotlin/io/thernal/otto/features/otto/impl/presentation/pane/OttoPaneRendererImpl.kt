package io.thernal.otto.features.otto.impl.presentation.pane

import io.thernal.otto.features.otto.api.presentation.pane.OttoPaneParams
import io.thernal.otto.features.otto.api.presentation.pane.OttoPaneRenderer
import io.thernal.otto.features.otto.impl.presentation.view.otto.OttoView
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

class OttoPaneRendererImpl : OttoPaneRenderer {
    @Composable
    override fun Render(
        params: OttoPaneParams,
        modifier: Modifier,
    ) {
        Box(modifier = modifier) {
            when (params) {
                OttoPaneParams.Chat -> OttoView(isTab = true)
            }
        }
    }
}
