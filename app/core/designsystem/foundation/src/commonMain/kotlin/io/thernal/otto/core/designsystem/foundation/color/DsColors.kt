package io.thernal.otto.core.designsystem.foundation.color

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.collections.immutable.ImmutableList

/**
 * The app's colour names, each a Material 3 role of the current scheme ([dsColors]); [accounts] is the ordered
 * palette an account's place picks from ([account]); [hues], the one a thing's place picks from to be told apart
 * from its peers at a glance ([hue]).
 */
@Immutable
data class DsColors(
    val background01: Color,
    val background02: Color,
    val background03: Color,
    val background04: Color,
    val background05: Color,
    val content01: Color,
    val content02: Color,
    val content03: Color,
    val content04: Color,
    val content05: Color,
    val interactive01: Color,
    val interactive02: Color,
    val interactiveDisabled: Color,
    val border01: Color,
    val border02: Color,
    val border03: Color,
    val overlay02: Color,
    val danger: Color,
    val dangerBg: Color,
    val attention: Color,
    val attentionBg: Color,
    val onAttention: Color,
    val onDanger: Color,
    /** An agent that finished its turn and the owner has not looked yet: a green that is neither teal nor amber. */
    val finished: Color,
    val onFinished: Color,
    val focusRing: Color,
    val shadow01: Color,
    val shadow02: Color,
    val accounts: ImmutableList<Color>,
    val hues: ImmutableList<DsHue>,
)

val LocalDsColors = staticCompositionLocalOf { dsColors(scheme = ottoLightScheme(), isDark = false) }
