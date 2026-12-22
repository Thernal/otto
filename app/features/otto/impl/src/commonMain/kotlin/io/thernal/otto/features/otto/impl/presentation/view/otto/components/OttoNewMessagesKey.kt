package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_new_message
import otto.features.otto.impl.generated.resources.otto_new_messages
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/** Over the thread while the owner reads further up: how many lines came since, and down to them on a press. */
@Composable
internal fun OttoNewMessagesKey(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DsButton(onClick = onClick, modifier = modifier, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
        DsIcon(icon = Lucide.ArrowDown, contentDescription = null, size = DsTheme.size.iconSm)
        DsText(
            text = if (count == 1) {
                stringResource(Res.string.otto_new_message)
            } else {
                stringResource(Res.string.otto_new_messages, count)
            },
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoNewMessagesKey(count = 3, onClick = {})
}
