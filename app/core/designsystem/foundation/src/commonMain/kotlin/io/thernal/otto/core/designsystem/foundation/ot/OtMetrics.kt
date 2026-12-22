package io.thernal.otto.core.designsystem.foundation.ot

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Where Otto is drawn: the computer's window, at a pointer's size, or the phone, at a finger's. */
enum class OtDevice {
    Desk,
    Phone,
}

/**
 * The measures of `tokens.css`: Linear's 2/4 px grid, its corners and its heights, and Otto's own layer — the window's
 * columns, the row of the left column, the bar — with the phone's sizes where `[data-device='phone']` changes them.
 */
@Immutable
data class OtMetrics(
    /** An icon button in a group's head. */
    val controlXs: Dp,
    /** A tab, a control inside a row. */
    val controlSm: Dp,
    /** A bar's controls, a menu's row, a button; the finger's floor on the phone. */
    val control: Dp,
    /** A form's field. */
    val controlLg: Dp,
    /** A one-line row in the left column. */
    val row: Dp,
    /** The bar over the middle of the window; the phone's app bar. */
    val bar: Dp,
    val iconSm: Dp,
    val icon: Dp,
    val iconLg: Dp,
    /** The smallest target: a pointer's, a finger's. */
    val targetMin: Dp,
    val radiusXs: Dp,
    val radiusSm: Dp,
    val radiusMd: Dp,
    val radiusLg: Dp,
    val radiusXl: Dp,
    /** The left column. */
    val paneSide: Dp,
    /** The numbers at the right. */
    val paneStats: Dp,
    val hairline: Dp = 1.dp,
) {
    companion object {
        val Desk = OtMetrics(
            controlXs = 22.dp,
            controlSm = 24.dp,
            control = 28.dp,
            controlLg = 32.dp,
            row = 30.dp,
            bar = 44.dp,
            iconSm = 12.dp,
            icon = 14.dp,
            iconLg = 16.dp,
            targetMin = 28.dp,
            radiusXs = 4.dp,
            radiusSm = 6.dp,
            radiusMd = 8.dp,
            radiusLg = 10.dp,
            radiusXl = 12.dp,
            paneSide = 256.dp,
            paneStats = 264.dp,
        )
        val Phone = Desk.copy(
            control = 44.dp,
            row = 48.dp,
            bar = 52.dp,
            icon = 20.dp,
            targetMin = 44.dp,
            radiusSm = 10.dp,
            radiusMd = 12.dp,
            radiusLg = 14.dp,
        )

        fun of(device: OtDevice): OtMetrics = when (device) {
            OtDevice.Desk -> Desk
            OtDevice.Phone -> Phone
        }
    }
}

/** Linear's 2/4 px grid: `--space-N`. */
object OtSpace {
    val s2 = 2.dp
    val s4 = 4.dp
    val s6 = 6.dp
    val s8 = 8.dp
    val s10 = 10.dp
    val s12 = 12.dp
    val s14 = 14.dp
    val s16 = 16.dp
    val s20 = 20.dp
    val s24 = 24.dp
    val s32 = 32.dp
}

/**
 * The tokens' motion: Material 3 Expressive's springs. [open] brings a panel in, [shut] takes it away, [fadeIn] and
 * [fadeOut] the contents.
 */
object OtMotion {
    fun <T> open(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 380f)

    fun <T> shut(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.9f, stiffness = 700f)

    fun <T> fadeIn(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)

    fun <T> fadeOut(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 3800f)
}
