package io.thernal.otto.features.home.impl.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme

/** A line saying there is nothing here. */
@Composable
internal fun QuietLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        style = OtTheme.type.body.copy(color = OtTheme.colors.content05),
        modifier = modifier.padding(horizontal = OtSpace.s16, vertical = OtSpace.s12),
    )
}
