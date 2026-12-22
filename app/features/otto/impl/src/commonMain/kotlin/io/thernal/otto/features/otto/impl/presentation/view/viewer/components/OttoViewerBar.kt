package io.thernal.otto.features.otto.impl.presentation.view.viewer.components

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_back
import otto.features.otto.impl.generated.resources.otto_file_share
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

@Immutable
internal data class OttoViewerBarCallbacks(
    val onBack: () -> Unit,
    val onShare: () -> Unit,
)

/** The file's name, back, and — once there is a copy to hand on — Share. */
@Composable
internal fun OttoViewerBar(
    name: String,
    hasShare: Boolean,
    callbacks: OttoViewerBarCallbacks,
    modifier: Modifier = Modifier,
) {
    DsAppBar(
        modifier = modifier,
        navigation = {
            DsIconButton(
                icon = Lucide.ArrowLeft,
                contentDescription = stringResource(Res.string.otto_back),
                onClick = callbacks.onBack,
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
            )
        },
    ) {
        DsText(
            text = name,
            modifier = Modifier.weight(1f),
            style = DsTheme.typography.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (hasShare) {
            DsIconButton(
                icon = Lucide.Share2,
                contentDescription = stringResource(Res.string.otto_file_share),
                onClick = callbacks.onShare,
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    OttoViewerBar(
        name = "Shopfront regress report.md",
        hasShare = true,
        callbacks = OttoViewerBarCallbacks(onBack = {}, onShare = {}),
    )
}
