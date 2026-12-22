package io.thernal.otto.apps.otto.shared.root.provider

import androidx.compose.runtime.Composable
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.DialogStyle
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.DropdownStyle
import io.thernal.otto.core.designsystem.overlay.api.presentation.sheet.BottomSheetStyle
import io.thernal.otto.core.designsystem.overlay.api.presentation.theme.OverlayStyles

/**
 * overlay-kit's looks in the design system's colours, once for every overlay: the page's own surface — overlay-kit's
 * neutral one is white in the dark theme too — its outlines and its drag handle. Behaviour stays the kit's.
 */
@Composable
internal fun appOverlayStyles(): OverlayStyles {
    val colors = DsTheme.colors
    return OverlayStyles(
        dialog = DialogStyle(containerColor = colors.background01, borderColor = colors.border01),
        bottomSheet = BottomSheetStyle(containerColor = colors.background01, dragHandleColor = colors.border02),
        dropdown = DropdownStyle(containerColor = colors.background01, borderColor = colors.border01),
    )
}
