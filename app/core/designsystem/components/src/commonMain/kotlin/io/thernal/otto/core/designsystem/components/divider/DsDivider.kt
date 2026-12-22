package io.thernal.otto.core.designsystem.components.divider

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** A hairline rule with [label] in the middle. */
@Composable
fun DsDivider(
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Rule(modifier = Modifier.weight(1f))
        DsText(
            text = label,
            style = DsTheme.typography.caption,
            color = colors.content02,
        )
        Rule(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun Rule(modifier: Modifier) {
    Box(
        modifier = modifier
            .height(DsTheme.borderWidth.hairline)
            .background(DsTheme.colors.border01),
    )
}

@DsPreview
@Composable
private fun Preview() {
    DsDivider(label = "or type the code")
}
