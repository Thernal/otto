package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquarePen
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.OverlayDropdown
import org.jetbrains.compose.resources.stringResource
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_files
import otto.features.otto.impl.generated.resources.otto_interrupt
import otto.features.otto.impl.generated.resources.otto_more
import otto.features.otto.impl.generated.resources.otto_renew

@Immutable
internal data class OttoMenuCallbacks(
    val onFiles: () -> Unit,
    val onStop: () -> Unit,
)

/**
 * What the head has no room for: the files agents handed over, a new session ([onRenew], asked about first: Otto starts over with an
 * empty context) and Stop, dimmed while Otto is not working.
 */
@Composable
internal fun OttoMenu(
    isStopEnabled: Boolean,
    onRenew: () -> Unit,
    callbacks: OttoMenuCallbacks,
    modifier: Modifier = Modifier,
) {
    var isOpen by remember { mutableStateOf(false) }
    var isRenewAsked by remember { mutableStateOf(false) }

    OttoRenewDialog(
        isVisible = isRenewAsked,
        onConfirm = {
            isRenewAsked = false
            onRenew()
        },
        onDismiss = { isRenewAsked = false },
    )
    OverlayDropdown(
        isExpanded = isOpen,
        onExpandedChange = { isExpanded -> isOpen = isExpanded },
        menuContent = {
            Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = DsTheme.space.space4)) {
                DsMenuItem(
                    text = stringResource(Res.string.otto_files),
                    icon = Lucide.FileText,
                    onClick = {
                        isOpen = false
                        callbacks.onFiles()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                DsMenuItem(
                    text = stringResource(Res.string.otto_renew),
                    icon = Lucide.SquarePen,
                    onClick = {
                        isOpen = false
                        isRenewAsked = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                DsMenuItem(
                    text = stringResource(Res.string.otto_interrupt),
                    icon = Lucide.Square,
                    onClick = {
                        if (isStopEnabled) {
                            isOpen = false
                            callbacks.onStop()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(
                            if (isStopEnabled) {
                                1f
                            } else {
                                DISABLED_ALPHA
                            },
                        )
                        .semantics {
                            if (!isStopEnabled) {
                                disabled()
                            }
                        },
                )
            }
        },
        modifier = modifier,
        placement = OverlayPlacement.BottomEnd,
        isWidthMatchingAnchor = false,
        isToggledByAnchor = false,
    ) {
        OtIconButton(
            icon = Lucide.EllipsisVertical,
            label = stringResource(Res.string.otto_more),
            onClick = { isOpen = !isOpen },
        )
    }
}

private const val DISABLED_ALPHA = 0.38f

@DsPreview
@Composable
private fun Preview() {
    OttoMenu(
        isStopEnabled = true,
        onRenew = {},
        callbacks = OttoMenuCallbacks(onFiles = {}, onStop = {}),
    )
}
