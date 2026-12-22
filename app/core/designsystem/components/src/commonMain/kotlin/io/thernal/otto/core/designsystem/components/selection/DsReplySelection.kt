package io.thernal.otto.core.designsystem.components.selection

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A selectable [content]: where the platform lets the selection's menu grow, it offers [replyLabel] beside Copy, and
 * [onReply] takes the words selected. Elsewhere it is a plain selection container.
 */
@Composable
expect fun DsReplySelection(
    replyLabel: String,
    onReply: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
)
