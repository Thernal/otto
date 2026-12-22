package io.thernal.otto.core.designsystem.components.account

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.color.account
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * An account's [name] with its colour's swatch beside it — the colour is never the only sign. [place] is the
 * account's place on the Mac (1-based), which picks the colour; a long name ends in an ellipsis.
 */
@Composable
fun DsAccount(
    name: String,
    place: Int,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val shape = DsTheme.rounding.radiusPill

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(DsTheme.size.dot)
                .background(color = colors.account(place), shape = shape)
                .border(width = DsTheme.borderWidth.hairline, color = colors.border03, shape = shape),
        )
        DsText(
            text = name,
            style = typography.label.copy(fontWeight = typography.weights.medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsAccount(name = "personal", place = 1)
        DsAccount(name = "client", place = 2)
        DsAccount(name = "freelance", place = PREVIEW_FOURTH)
    }
}

private const val PREVIEW_FOURTH = 4
