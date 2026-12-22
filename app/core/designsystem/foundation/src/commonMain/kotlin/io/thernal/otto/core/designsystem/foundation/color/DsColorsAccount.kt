package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.ui.graphics.Color

/** The pastel of the account at [place] (1-based, as the Mac numbers them); past the palette it wraps to 1. */
fun DsColors.account(place: Int): Color {
    return accounts[(place - 1).mod(accounts.size)]
}
