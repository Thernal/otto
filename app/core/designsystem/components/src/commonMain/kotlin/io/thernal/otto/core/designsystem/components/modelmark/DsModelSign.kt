package io.thernal.otto.core.designsystem.components.modelmark

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircle
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A small sign beside a name, the size of a [DsModelMark]: started in a terminal, written to directly. */
@Composable
fun DsModelSign(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.size(DsTheme.size.modelMark),
        contentAlignment = Alignment.Center,
    ) {
        DsIcon(
            icon = icon,
            contentDescription = description,
            size = DsTheme.size.iconSign,
            tint = DsTheme.colors.content02,
        )
    }
}

@DsAccentsPreview
@Composable
private fun Preview() {
    DsModelSign(icon = Lucide.MessageCircle, description = "You wrote to it directly")
}
