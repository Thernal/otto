package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_file_not_sent
import otto.features.sessions.impl.generated.resources.chat_file_remove
import otto.features.sessions.impl.generated.resources.chat_file_retry
import otto.features.sessions.impl.generated.resources.chat_file_retry_label
import otto.features.sessions.impl.generated.resources.chat_file_uploading
import otto.features.sessions.impl.generated.resources.chat_photo_detail
import com.composables.icons.lucide.File
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCw
import io.thernal.otto.core.designsystem.components.chip.DsChip
import io.thernal.otto.core.designsystem.components.composer.DsComposerAttached
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAttachedItem
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.stringResource

/**
 * The photos and files on the agent's next message, above the field: a card each with its name, and its size or how
 * far it is; one that did not go says so and has a Retry beside it. A card's corner takes it off.
 */
@Composable
internal fun ChatAttachedRow(
    items: ImmutableList<ChatAttachedItem>,
    onRetry: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val detail = if (item.isPhoto) {
                stringResource(Res.string.chat_photo_detail)
            } else {
                item.size
            }
            DsComposerAttached(
                name = item.name,
                detail = when {
                    item.isFailed -> stringResource(Res.string.chat_file_not_sent, detail)
                    item.percent != null -> stringResource(Res.string.chat_file_uploading, detail, item.percent)
                    else -> detail
                },
                onRemove = { onRemove(item.id) },
                removeDescription = stringResource(Res.string.chat_file_remove, item.name),
                icon = if (item.isPhoto) {
                    Lucide.Image
                } else {
                    Lucide.File
                },
                isFailed = item.isFailed,
            )
            if (item.isFailed) {
                val retry = stringResource(Res.string.chat_file_retry, item.name)
                DsChip(
                    isSelected = false,
                    onClick = { onRetry(item.id) },
                    role = Role.Button,
                    modifier = Modifier.semantics { contentDescription = retry },
                ) {
                    DsIcon(icon = Lucide.RotateCw, contentDescription = null, size = DsTheme.size.iconSm)
                    DsText(text = stringResource(Res.string.chat_file_retry_label), maxLines = 1)
                }
            }
        }
    }
}
