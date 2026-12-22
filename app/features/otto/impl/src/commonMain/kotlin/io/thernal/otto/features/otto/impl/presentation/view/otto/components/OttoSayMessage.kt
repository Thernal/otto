package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_copy_code
import otto.features.otto.impl.generated.resources.otto_reply
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Terminal
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.markdown.DsCodeCopy
import io.thernal.otto.core.designsystem.components.markdown.DsMarkdown
import io.thernal.otto.core.designsystem.components.say.DsSay
import io.thernal.otto.core.designsystem.components.say.DsSayCallbacks
import io.thernal.otto.core.designsystem.components.selection.DsReplySelection
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.otto.impl.domain.model.OttoGlyph
import io.thernal.otto.features.otto.impl.domain.model.OttoSayCommand
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayIcon
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayKeyItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoSayLinkItem
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

/** [isKeySent]: a key of this message was sent, or is going. */
internal data class OttoSayMessageState(
    val id: String,
    val say: OttoSayItem,
    val isKeySent: Boolean,
)

@Immutable
internal data class OttoSayMessageCallbacks(
    val onKey: (OttoSayKeyItem) -> Unit,
    val onLink: (String) -> Unit,
    val onReply: (String?) -> Unit,
)

/**
 * Otto's message as a title with its description: folded unless it came open, its link at the title's end, its keys
 * under it, Otto's pick filled.
 */
@Composable
internal fun OttoSayMessage(
    state: OttoSayMessageState,
    callbacks: OttoSayMessageCallbacks,
    modifier: Modifier = Modifier,
) {
    val say = state.say
    var isOpen by rememberSaveable(state.id) { mutableStateOf(say.isOpen) }
    val body = say.body
    val link = say.link
    val copy = DsCodeCopy(
        icon = Lucide.Copy,
        doneIcon = Lucide.Check,
        label = stringResource(Res.string.otto_copy_code),
    )

    DsReplySelection(
        replyLabel = stringResource(Res.string.otto_reply),
        onReply = { selected -> callbacks.onReply(selected) },
    ) {
        DsSay(
            title = say.title,
            isOpen = isOpen,
            callbacks = DsSayCallbacks(
                onToggle = { isOpen = !isOpen },
                onLink = { link?.let { shown -> callbacks.onLink(shown.route) } },
            ),
            modifier = modifier,
            icon = say.icon.toImageVector(),
            state = say.glyph?.toDsState(),
            linkLabel = link?.label,
            keys = if (say.keys.isEmpty()) {
                null
            } else {
                { SayKeys(state = state, onKey = callbacks.onKey) }
            },
            description = if (body == null) {
                null
            } else {
                { DsMarkdown(text = body, copy = copy) }
            },
        )
    }
}

@Composable
private fun SayKeys(
    state: OttoSayMessageState,
    onKey: (OttoSayKeyItem) -> Unit,
) {
    state.say.keys.forEachIndexed { index, item ->
        key(index) {
            DsButton(
                onClick = { onKey(item) },
                emphasis = if (item.isPick) {
                    DsButtonEmphasis.primary
                } else {
                    DsButtonEmphasis.secondary
                },
                size = DsButtonSize.small,
                enabled = !state.isKeySent,
            ) {
                DsText(text = item.label)
            }
        }
    }
}

private fun OttoGlyph.toDsState(): DsState {
    return when (this) {
        OttoGlyph.Working -> DsState.Working

        OttoGlyph.Asks,
        OttoGlyph.Permission,
        OttoGlyph.Stuck,
        -> DsState.Needs

        OttoGlyph.Done -> DsState.Done

        OttoGlyph.Failed -> DsState.Failed
    }
}

private fun OttoSayIcon.toImageVector(): ImageVector {
    return when (this) {
        OttoSayIcon.Default -> Lucide.Sparkles
        OttoSayIcon.ArrowRight -> Lucide.ArrowRight
        OttoSayIcon.Plus -> Lucide.Plus
        OttoSayIcon.Message -> Lucide.MessageSquare
        OttoSayIcon.Terminal -> Lucide.Terminal
        OttoSayIcon.Git -> Lucide.GitBranch
        OttoSayIcon.Cpu -> Lucide.Cpu
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoSayMessage(
        state = OttoSayMessageState(
            id = "1",
            say = OttoSayItem(
                title = "Which agent should take it?",
                body = "**Figma fidelity** is idle on develop.",
                glyph = OttoGlyph.Asks,
                icon = OttoSayIcon.Default,
                isOpen = true,
                link = OttoSayLinkItem(label = "Open", route = "otto://otto"),
                keys = persistentListOf(
                    OttoSayKeyItem(
                        label = "Figma fidelity",
                        command = OttoSayCommand(name = "tell", macId = "m", args = mapOf("text" to "Figma")),
                        isPick = true,
                    ),
                ),
            ),
            isKeySent = false,
        ),
        callbacks = OttoSayMessageCallbacks(onKey = {}, onLink = {}, onReply = {}),
    )
}
