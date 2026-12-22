package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.coroutines.launch

/**
 * The line above the composer: how the last press ended. An error is in the danger ink with Retry (where trying
 * again makes sense) and a dismiss key; the full text is its tooltip when it is cut.
 */
@Composable
internal fun DeskNoticeLine(
    notice: DeskNotice,
    onRetry: suspend (DeskRetry) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val colors = DsTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = DsTheme.space.space16),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeskTip(text = notice.text, modifier = Modifier.weight(1f)) {
            DsText(
                text = notice.text,
                style = DsTheme.typography.caption,
                color = if (notice.isError) colors.danger else colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (notice.isError) {
            if (notice.retry != DeskRetry.None) {
                DsButton(
                    onClick = { scope.launch { onRetry(notice.retry) } },
                    emphasis = DsButtonEmphasis.quiet,
                    size = DsButtonSize.small,
                ) {
                    DsText(text = "Retry", style = DsTheme.typography.caption.copy(fontWeight = DsTheme.typography.weights.medium))
                }
            }
            DsIconButton(
                icon = Lucide.X,
                contentDescription = "Dismiss",
                onClick = onDismiss,
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
                density = DsDensity.Desk,
            )
        }
    }
}
