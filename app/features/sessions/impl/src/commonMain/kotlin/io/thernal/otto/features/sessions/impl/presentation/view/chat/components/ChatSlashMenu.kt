package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_slash_dialog
import otto.features.sessions.impl.generated.resources.chat_slash_menu
import com.composables.icons.lucide.Command
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Terminal
import com.composables.icons.lucide.Zap
import io.thernal.otto.core.designsystem.components.slashmenu.DsSlashItem
import io.thernal.otto.core.designsystem.components.slashmenu.DsSlashMenu
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.domain.model.SlashSource
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatSlashItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource

/**
 * The session's slash commands that fit what follows the draft's `/`, rising over the composer: Claude Code's own,
 * then its skills, commands and plugins', each with what it does. [onSelect] takes one into the draft by its name.
 */
@Composable
internal fun ChatSlashMenu(
    items: State<ImmutableList<ChatSlashItem>>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = items.value
    if (shown.isEmpty()) {
        return
    }
    val dialog = stringResource(Res.string.chat_slash_dialog)
    DsSlashMenu(
        items = shown
            .map { item ->
                DsSlashItem(
                    icon = when (item.source) {
                        SlashSource.BuiltIn -> Lucide.Terminal
                        SlashSource.Skill -> Lucide.Sparkles
                        SlashSource.Command -> Lucide.Command
                        SlashSource.Plugin -> Lucide.Zap
                    },
                    command = "/" + item.name,
                    value = if (item.isDialog) {
                        "${item.description} · $dialog"
                    } else {
                        item.description
                    },
                )
            }
            .toImmutableList(),
        selected = NONE_SELECTED,
        description = stringResource(Res.string.chat_slash_menu),
        onSelect = { index -> shown.getOrNull(index)?.let { item -> onSelect(item.name) } },
        modifier = modifier.padding(horizontal = DsTheme.space.space12),
    )
}

/** A phone has no key to move a highlight with: none is. */
private const val NONE_SELECTED = -1

@DsPreview
@Composable
private fun Preview() {
    ChatSlashMenu(
        items = rememberUpdatedState(
            persistentListOf(
                item(name = "compact", description = "Compact the conversation, keeping a summary of it"),
                item(name = "model", description = "Switch the model: opus, sonnet, haiku…", isDialog = true),
                item(
                    name = "vault-todo",
                    description = "Add, complete, postpone, list vault todos",
                    source = SlashSource.Skill,
                ),
                item(name = "android-cli:android-cli", description = "The android CLI", source = SlashSource.Plugin),
            ),
        ),
        onSelect = {},
    )
}

private fun item(
    name: String,
    description: String,
    source: SlashSource = SlashSource.BuiltIn,
    isDialog: Boolean = false,
): ChatSlashItem {
    return ChatSlashItem(name = name, description = description, source = source, isDialog = isDialog)
}
