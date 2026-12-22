package io.thernal.otto.core.designsystem.components.repofolder

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import io.thernal.otto.core.designsystem.components.agentline.AgentLineTag
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.path.RepoPath
import io.thernal.otto.core.designsystem.components.repofolder.preview.DsRepoFolderPreview
import io.thernal.otto.core.designsystem.components.repofolder.preview.DsRepoFolderPreviewProvider
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.tree.treePad
import io.thernal.otto.core.designsystem.foundation.theme.DsAccentsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * A repo as a folder over its agents: a chevron, its [name] and [path], and the [count] of its agents. [state] is what
 * its agents do together, open or folded ([isOpen]); while folded, a [tag] (what waits inside, in a word) shows in its
 * place. [toggleLabel] names the press, [countDescription] says the count aloud and [stateDescription] the state;
 * [newLabel] names the key [DsRepoFolderCallbacks.onNew] adds, [longPressLabel] what
 * [DsRepoFolderCallbacks.onLongPress] does. A null [path] draws no path line.
 */
@Composable
fun DsRepoFolder(
    name: String,
    path: String?,
    count: Int,
    isOpen: Boolean,
    toggleLabel: String,
    countDescription: String,
    callbacks: DsRepoFolderCallbacks,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
    state: DsState? = null,
    stateDescription: String? = null,
    newLabel: String? = null,
    longPressLabel: String? = null,
    tag: String? = null,
    tagState: DsState? = null,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val isDesk = density == DsDensity.Desk
    val interactionSource = remember { MutableInteractionSource() }
    val height = if (isDesk) {
        DsTheme.frame.rowRepoDesk
    } else {
        DsTheme.frame.rowRepo
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = height)
                .clip(
                    if (isDesk) {
                        DsTheme.rounding.radiusXs
                    } else {
                        DsTheme.rounding.radiusSm
                    },
                )
                .pointerHoverIcon(PointerIcon.Hand)
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    role = Role.Button,
                    onClickLabel = toggleLabel,
                    onLongClickLabel = longPressLabel,
                    onLongClick = callbacks.onLongPress,
                    onClick = callbacks.onToggle,
                )
                .padding(
                    start = treePad(density),
                    top = if (isDesk) {
                        space.space2
                    } else {
                        space.space4
                    },
                    end = if (isDesk) {
                        space.space8
                    } else {
                        space.space12
                    },
                    bottom = if (isDesk) {
                        space.space2
                    } else {
                        space.space4
                    },
                ),
            horizontalArrangement = Arrangement.spacedBy(space.space6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsIcon(
                icon = Lucide.Folder,
                contentDescription = null,
                size = DsTheme.size.iconSm,
                tint = colors.content03,
            )
            Column(modifier = Modifier.weight(1f)) {
                DsText(
                    text = name,
                    style = typography.caption.copy(fontWeight = typography.weights.medium),
                    color = colors.content02,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (path != null) {
                    RepoPath(
                        path = path,
                        style = if (isDesk) {
                            typography.micro
                        } else {
                            typography.caption
                        },
                        color = colors.content02,
                    )
                }
            }
            if (!isOpen && tag != null) {
                AgentLineTag(text = tag, state = tagState)
            } else if (state != null) {
                DsStateGlyph(state = state, contentDescription = stateDescription, size = DsTheme.frame.glyphSmall)
            }
            DsText(
                text = count.toString(),
                modifier = Modifier.semantics { contentDescription = countDescription },
                style = typography.captionNum.copy(fontWeight = typography.weights.medium),
                color = colors.content02,
                maxLines = 1,
            )
            RepoFolderChevron(isOpen = isOpen)
        }
        val onNew = callbacks.onNew
        if (onNew != null && newLabel != null) {
            DsIconButton(
                icon = Lucide.Plus,
                contentDescription = newLabel,
                onClick = onNew,
                emphasis = DsButtonEmphasis.quiet,
                density = density,
            )
        }
    }
}

@DsAccentsPreview
@Composable
private fun Preview(@PreviewParameter(DsRepoFolderPreviewProvider::class) preview: DsRepoFolderPreview) {
    DsRepoFolder(
        name = preview.name,
        path = preview.path,
        count = preview.count,
        isOpen = preview.isOpen,
        toggleLabel = "Fold",
        countDescription = "${preview.count} agents",
        callbacks = DsRepoFolderCallbacks(onToggle = {}, onNew = {}.takeIf { preview.density == DsDensity.Desk }),
        density = preview.density,
        state = preview.state,
        tag = preview.tag,
        tagState = preview.state,
        newLabel = "New agent",
    )
}
