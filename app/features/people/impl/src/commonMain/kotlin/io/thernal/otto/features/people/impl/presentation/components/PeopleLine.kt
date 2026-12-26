package io.thernal.otto.features.people.impl.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview

/** A line saying there is nothing here. */
@Composable
internal fun PeopleLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        style = OtTheme.type.body.copy(color = OtTheme.colors.content05),
        modifier = modifier.padding(horizontal = OtSpace.s12, vertical = OtSpace.s8),
    )
}

@DsPreview
@Composable
private fun Preview() {
    PeopleLine(text = "Nothing asked yet")
}
