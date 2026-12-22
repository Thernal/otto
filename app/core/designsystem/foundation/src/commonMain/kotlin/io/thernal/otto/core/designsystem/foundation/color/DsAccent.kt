package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.runtime.Immutable

/** One of the accent swatches: its [name] (a key for strings and tests) and OkLCh [hue]. */
@Immutable
data class DsAccent(
    val name: String,
    val hue: Int,
)

/** The eight accent swatches, the default first; any other hue 0..359 is the custom one. */
val DsAccents: List<DsAccent> = listOf(
    DsAccent(name = "yellow", hue = DEFAULT_ACCENT_HUE),
    DsAccent(name = "orange", hue = 55),
    DsAccent(name = "red", hue = 25),
    DsAccent(name = "pink", hue = 350),
    DsAccent(name = "violet", hue = 300),
    DsAccent(name = "blue", hue = 255),
    DsAccent(name = "teal", hue = 190),
    DsAccent(name = "green", hue = 145),
)
