package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The body of a page that is not a list of rows: sections stacked in the page's padding, scrolling when they run long;
 * no wider than [maxWidth] when it is given, centred in the page (Settings).
 */
@Composable
internal fun DeskPageColumn(
    modifier: Modifier = Modifier,
    maxWidth: Dp = Dp.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .padding(DsTheme.space.space16),
            verticalArrangement = Arrangement.spacedBy(DsTheme.space.space24),
            content = content,
        )
    }
}
