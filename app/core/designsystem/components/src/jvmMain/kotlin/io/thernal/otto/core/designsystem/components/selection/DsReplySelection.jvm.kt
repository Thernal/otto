package io.thernal.otto.core.designsystem.components.selection

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
actual fun DsReplySelection(
    replyLabel: String,
    onReply: (String) -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    SelectionContainer(modifier = modifier, content = content)
}
