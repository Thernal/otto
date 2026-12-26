package io.thernal.otto.features.people.impl.presentation.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview

/** The six digits both screens show, in two threes: `472 916`. */
@Composable
internal fun CodeToCompare(
    number: String,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = number.chunked(DIGITS).joinToString(separator = " "),
        style = OtTheme.type.code.copy(
            color = OtTheme.colors.content01,
            fontSize = 40.sp,
            lineHeight = 48.sp,
            fontWeight = OtType.Medium,
            textAlign = TextAlign.Center,
        ),
        modifier = modifier,
    )
}

private const val DIGITS = 3

@DsPreview
@Composable
private fun Preview() {
    CodeToCompare(number = "472916")
}
