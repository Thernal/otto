package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_attach
import otto.features.sessions.impl.generated.resources.chat_attach_close
import otto.features.sessions.impl.generated.resources.chat_attach_files
import otto.features.sessions.impl.generated.resources.chat_attach_files_caption
import otto.features.sessions.impl.generated.resources.chat_attach_photos
import otto.features.sessions.impl.generated.resources.chat_attach_photos_caption
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Paperclip
import io.thernal.otto.core.designsystem.components.composer.DsComposerAttach
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.OverlayDropdown
import org.jetbrains.compose.resources.stringResource

/**
 * The clip inside the agent's composer (round 14's third composer) and its menu: Photos and Files, each the system's
 * picker; one the platform lacks is left out. [isEnabled] `false` once four are on the message.
 */
@Composable
internal fun ChatAttachMenu(
    onPhotos: (() -> Unit)?,
    onFiles: (() -> Unit)?,
    isEnabled: Boolean,
) {
    var isOpen by remember { mutableStateOf(false) }

    OverlayDropdown(
        isExpanded = isOpen,
        onExpandedChange = { isExpanded -> isOpen = isExpanded },
        menuContent = {
            Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = DsTheme.space.space6)) {
                onPhotos?.let { open ->
                    DsMenuItem(
                        text = stringResource(Res.string.chat_attach_photos),
                        icon = Lucide.Image,
                        onClick = {
                            isOpen = false
                            open()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        caption = stringResource(Res.string.chat_attach_photos_caption),
                    )
                }
                onFiles?.let { open ->
                    DsMenuItem(
                        text = stringResource(Res.string.chat_attach_files),
                        icon = Lucide.Paperclip,
                        onClick = {
                            isOpen = false
                            open()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        caption = stringResource(Res.string.chat_attach_files_caption),
                    )
                }
            }
        },
        placement = OverlayPlacement.TopEnd,
        isWidthMatchingAnchor = false,
        isToggledByAnchor = false,
    ) {
        DsComposerAttach(
            isOpen = isOpen,
            onToggle = { isOpen = !isOpen },
            description = stringResource(Res.string.chat_attach),
            closeDescription = stringResource(Res.string.chat_attach_close),
            enabled = isEnabled,
        )
    }
}
