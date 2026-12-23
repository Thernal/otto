package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.DialogStyle
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.DropdownStyle
import io.thernal.otto.core.designsystem.overlay.api.presentation.sheet.BottomSheetStyle
import io.thernal.otto.core.designsystem.overlay.api.presentation.theme.OverlayStyles
import io.thernal.otto.core.designsystem.overlay.api.presentation.tooltip.TooltipCaret
import io.thernal.otto.core.designsystem.overlay.api.presentation.tooltip.TooltipStyle

/**
 * The calm design's overlays, as overlay-kit draws them: every colour, shape and duration from the Ot tokens, so a
 * kit update never changes how Otto looks. The root installs [otOverlayStyles] with `OverlayTheme`; the components
 * pass their own style too, so a menu looks the same under any root.
 */
@Composable
fun otOverlayStyles(): OverlayStyles = OverlayStyles(
    dialog = otDialogStyle(),
    bottomSheet = otSheetStyle(),
    dropdown = otDropdownStyle(),
    tooltip = otTooltipStyle(),
)

/** A menu on the computer: the floating surface, a hairline, a quick fade. */
@Composable
fun otDropdownStyle(): DropdownStyle {
    val colors = OtTheme.colors
    return DropdownStyle(
        containerColor = colors.background04,
        borderColor = colors.border03,
        borderWidth = Hairline,
        shape = RoundedCornerShape(OtTheme.metrics.radiusMd),
        edgeMargin = OtSpace.s6,
        anchorSpacing = OtSpace.s2,
        animationMillis = MENU_MS,
        enterScale = MENU_SCALE,
    )
}

/** A dialog: the floating surface over the scrim, its own padding left to its content. */
@Composable
fun otDialogStyle(): DialogStyle {
    val colors = OtTheme.colors
    return DialogStyle(
        containerColor = colors.background04,
        borderColor = colors.border03,
        borderWidth = Hairline,
        shape = RoundedCornerShape(OtTheme.metrics.radiusLg),
        contentPadding = PaddingValues(0.dp),
        scrimColor = colors.scrim,
        animationMillis = MENU_MS,
        enterScale = DIALOG_SCALE,
    )
}

/** A dialog on the phone: clear of the screen's edges, and above the open keyboard. */
fun Modifier.otDialogPlace(): Modifier {
    return this.imePadding().padding(horizontal = OtSpace.s16).widthIn(max = DialogMost)
}

/** A menu on the phone: a sheet from the bottom, its corners a step rounder than a card's. */
@Composable
fun otSheetStyle(): BottomSheetStyle {
    val colors = OtTheme.colors
    val corner = OtTheme.metrics.radiusLg + OtSpace.s4
    return BottomSheetStyle(
        containerColor = colors.background04,
        shape = RoundedCornerShape(topStart = corner, topEnd = corner),
        contentPadding = PaddingValues(0.dp),
        scrimColor = colors.scrim,
        dragHandleColor = colors.border03,
    )
}

/** A tooltip: small words on the floating surface, no caret. */
@Composable
fun otTooltipStyle(): TooltipStyle {
    val colors = OtTheme.colors
    return TooltipStyle(
        containerColor = colors.background04,
        borderColor = colors.border03,
        borderWidth = Hairline,
        cornerRadius = OtTheme.metrics.radiusSm,
        caret = TooltipCaret(isEnabled = false),
        contentPadding = PaddingValues(horizontal = OtSpace.s8, vertical = OtSpace.s4),
        edgeMargin = OtSpace.s6,
        anchorSpacing = OtSpace.s6,
        enterMillis = MENU_MS,
        exitMillis = MENU_MS,
        initialScale = MENU_SCALE,
        autoDismissMillis = Long.MAX_VALUE,
    )
}

private const val MENU_MS = 120
private const val MENU_SCALE = 0.98f
private const val DIALOG_SCALE = 0.96f

private val DialogMost = 420.dp
