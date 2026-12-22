package io.thernal.otto.core.designsystem.overlay.testing

import io.thernal.otto.core.designsystem.overlay.api.presentation.dialog.LocalDialogRenderer
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.LocalDropdownRenderer
import io.thernal.otto.core.designsystem.overlay.api.presentation.sheet.LocalBottomSheetRenderer
import io.thernal.otto.core.designsystem.overlay.api.presentation.showcase.LocalShowcaseRenderer
import io.thernal.otto.core.designsystem.overlay.api.presentation.tooltip.LocalTooltipRenderer
import kotlin.test.Test
import kotlin.test.assertEquals

class InlineOverlayRenderersTest {

    @Test
    fun `replaces every anchored and modal overlay renderer`() {
        assertEquals(
            setOf(
                LocalDialogRenderer,
                LocalBottomSheetRenderer,
                LocalDropdownRenderer,
                LocalTooltipRenderer,
                LocalShowcaseRenderer,
            ),
            InlineOverlayRenderers.values().map { it.compositionLocal }.toSet(),
        )
    }
}
