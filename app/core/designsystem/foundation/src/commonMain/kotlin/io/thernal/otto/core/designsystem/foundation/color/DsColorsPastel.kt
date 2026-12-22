package io.thernal.otto.core.designsystem.foundation.color

/**
 * The inks of what sits on an account's colour. Those colours are Material containers of the current scheme
 * (light in the light scheme, deep in the dark one), so the scheme's own inks read on them.
 */
fun DsColors.onPastel(): DsColors {
    return copy(background02 = background04, shadow01 = shadow02)
}
