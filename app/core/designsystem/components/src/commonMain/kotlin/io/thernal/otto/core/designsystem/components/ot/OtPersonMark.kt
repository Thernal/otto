package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview

/** A person: the first letter of their [name] in a ring, no state's glyph and no state's colour. */
@Composable
fun OtPersonMark(
    name: String,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    Box(
        modifier = modifier.size(MarkSize).background(color = colors.overlay10, shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = name.trim().take(1).uppercase(),
            style = OtTheme.type.small.copy(color = colors.content02, fontWeight = OtType.Medium),
        )
    }
}

private val MarkSize = 24.dp

@DsPreview
@Composable
private fun Preview() {
    OtPersonMark(name = "Mira")
}
