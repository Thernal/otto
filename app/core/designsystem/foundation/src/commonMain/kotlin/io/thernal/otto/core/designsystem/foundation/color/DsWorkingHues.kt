package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/*
 * What moves — an agent at work — is the palette's teal: never the accent, the attention amber or the error red,
 * which stay for the choice, what needs you and what failed.
 */

/** An agent at work: its edge and its turning mark. */
val DsColors.working: Color
    get() = hue(WORKING_PLACE).accent

/** The word "Working": the teal moved toward its ink, so it reads as text on the page. */
val DsColors.workingText: Color
    get() = lerp(start = hue(WORKING_PLACE).accent, stop = hue(WORKING_PLACE).onContainer, fraction = INK_SHARE)

private const val WORKING_PLACE = 5
private const val INK_SHARE = 0.38f
