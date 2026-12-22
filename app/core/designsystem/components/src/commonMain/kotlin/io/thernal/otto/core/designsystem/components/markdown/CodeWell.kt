package io.thernal.otto.core.designsystem.components.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The design's command well: a long line scrolls sideways instead of wrapping. With [copy], a key at its end copies
 * the whole block — beside a one-line command, at the top of a longer block.
 */
@Composable
internal fun CodeWell(
    code: String,
    style: TextStyle,
    copy: DsCodeCopy?,
) {
    val shape = DsTheme.rounding.radiusSm
    val space = DsTheme.space

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color = DsTheme.colors.background03, shape = shape)
            .clip(shape),
        verticalAlignment = if (code.trimEnd().contains('\n')) {
            Alignment.Top
        } else {
            Alignment.CenterVertically
        },
    ) {
        DsText(
            text = code,
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(
                    start = space.space16,
                    end = if (copy == null) {
                        space.space16
                    } else {
                        space.space4
                    },
                    top = space.space12,
                    bottom = space.space12,
                ),
            style = style,
        )
        if (copy != null) {
            CodeCopyKey(code = code, copy = copy)
        }
    }
}
