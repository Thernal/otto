package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.ClipboardPaste
import com.composables.icons.lucide.Keyboard
import com.composables.icons.lucide.KeyboardOff
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquarePlus
import com.composables.icons.lucide.Paperclip
import io.thernal.otto.core.designsystem.components.ot.OtKey
import io.thernal.otto.core.designsystem.components.ot.OtKeyBar
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupKey
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_attach
import otto.features.sessions.impl.generated.resources.group_key_alt
import otto.features.sessions.impl.generated.resources.group_key_ctrl
import otto.features.sessions.impl.generated.resources.group_key_down
import otto.features.sessions.impl.generated.resources.group_key_esc
import otto.features.sessions.impl.generated.resources.group_key_left
import otto.features.sessions.impl.generated.resources.group_key_right
import otto.features.sessions.impl.generated.resources.group_key_tab
import otto.features.sessions.impl.generated.resources.group_key_up
import otto.features.sessions.impl.generated.resources.group_keyboard_hide
import otto.features.sessions.impl.generated.resources.group_keyboard_show
import otto.features.sessions.impl.generated.resources.group_notes_comment
import otto.features.sessions.impl.generated.resources.group_paste

/** What the key bar shows as held, up or open. */
internal data class GroupKeysState(
    val isCtrl: Boolean,
    val isAlt: Boolean,
    val isKeyboardUp: Boolean,
    val isAttaching: Boolean,
    val isCommenting: Boolean,
)

/**
 * The keys a phone's keyboard lacks: the ones used most first, the rest a swipe away. Ctrl and Alt hold for the next
 * character, the arrows go on while held. At the right, always there: a comment on a line it wrote, a photo or a file ([onAttach],
 * none where the platform has no picker) and the keyboard, which has a mic of its own.
 */
@Composable
internal fun GroupKeys(
    state: GroupKeysState,
    onIntent: (GroupIntent) -> Unit,
    onPaste: () -> Unit,
    onKeyboard: () -> Unit,
    onComment: () -> Unit,
    onAttach: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    fun named(
        label: String,
        key: GroupKey,
    ) = OtKey(label = label, onClick = { onIntent(GroupIntent.Press(key = key)) })

    fun written(text: String) = OtKey(label = text, onClick = { onIntent(GroupIntent.Type(text = text)) })

    OtKeyBar(
        keys = listOf(
            named(label = stringResource(Res.string.group_key_esc), key = GroupKey.Escape),
            named(label = stringResource(Res.string.group_key_tab), key = GroupKey.Tab),
            OtKey(
                label = stringResource(Res.string.group_key_ctrl),
                onClick = { onIntent(GroupIntent.HoldCtrl) },
                isHeld = state.isCtrl,
            ),
            named(label = stringResource(Res.string.group_key_up), key = GroupKey.Up)
                .copy(icon = Lucide.ArrowUp, isRepeated = true),
            named(label = stringResource(Res.string.group_key_down), key = GroupKey.Down)
                .copy(icon = Lucide.ArrowDown, isRepeated = true),
            named(label = stringResource(Res.string.group_key_left), key = GroupKey.Left)
                .copy(icon = Lucide.ArrowLeft, isRepeated = true),
            named(label = stringResource(Res.string.group_key_right), key = GroupKey.Right)
                .copy(icon = Lucide.ArrowRight, isRepeated = true),
            named(label = "⇧" + stringResource(Res.string.group_key_tab), key = GroupKey.BackTab),
            named(label = "^C", key = GroupKey.Interrupt),
            written(text = "/"),
            OtKey(label = stringResource(Res.string.group_paste), onClick = onPaste, icon = Lucide.ClipboardPaste),
            OtKey(
                label = stringResource(Res.string.group_key_alt),
                onClick = { onIntent(GroupIntent.HoldAlt) },
                isHeld = state.isAlt,
            ),
            written(text = "-"),
            written(text = "|"),
            written(text = "~"),
            named(label = "pgup", key = GroupKey.PageUp),
            named(label = "pgdn", key = GroupKey.PageDown),
            named(label = "home", key = GroupKey.Home),
            named(label = "end", key = GroupKey.End),
            named(label = "del", key = GroupKey.Delete),
        ),
        end = listOfNotNull(
            OtKey(
                label = stringResource(Res.string.group_notes_comment),
                onClick = onComment,
                icon = Lucide.MessageSquarePlus,
                isHeld = state.isCommenting,
            ),
            onAttach?.let { attach ->
                OtKey(
                    label = stringResource(Res.string.chat_attach),
                    onClick = attach,
                    icon = Lucide.Paperclip,
                    isHeld = state.isAttaching,
                )
            },
            if (state.isKeyboardUp) {
                OtKey(
                    label = stringResource(Res.string.group_keyboard_hide),
                    onClick = onKeyboard,
                    icon = Lucide.KeyboardOff,
                )
            } else {
                OtKey(
                    label = stringResource(Res.string.group_keyboard_show),
                    onClick = onKeyboard,
                    icon = Lucide.Keyboard,
                )
            },
        ),
        modifier = modifier,
    )
}
