package io.thernal.otto.core.designsystem.components.loadbanner

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A quiet warning over the load: what is wrong ([title]) and what happens because of it ([text]). */
@Composable
fun DsLoadBanner(
    title: String,
    text: String,
    modifier: Modifier = Modifier,
) {
    val typography = DsTheme.typography
    val space = DsTheme.space

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(color = DsTheme.colors.background03, shape = DsTheme.rounding.radiusMd)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = space.space12, vertical = space.space10),
        horizontalArrangement = Arrangement.spacedBy(space.space10),
    ) {
        DsIcon(icon = Lucide.TriangleAlert, contentDescription = null, size = DsTheme.size.iconSm)
        Column(modifier = Modifier.weight(1f)) {
            DsText(text = title, style = typography.label.copy(fontWeight = typography.weights.medium))
            DsText(text = text, style = typography.caption)
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsLoadBanner(title = "Over budget", text = "Yours runs; Otto holds 2")
}
