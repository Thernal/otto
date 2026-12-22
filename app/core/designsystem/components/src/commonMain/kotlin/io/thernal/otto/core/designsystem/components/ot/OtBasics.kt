package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Link
import com.composables.icons.lucide.LoaderCircle
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircleQuestionMark
import com.composables.icons.lucide.ShieldQuestionMark
import com.composables.icons.lucide.SquareTerminal
import com.composables.icons.lucide.TriangleAlert
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.tooltip.OverlayTooltip
import kotlinx.coroutines.delay

/**
 * What a row, a tab or a folded section says by one glyph — the one that needs the owner most, in this order:
 * [Perm], [Ask], [Fail], [Work], [Pending], [Queue], [Done], [Idle]. [Link], [File], [Term] and [Look] are what waits for a look.
 */
enum class OtStateKind(val word: String) {
    Perm("Asks permission"),
    Ask("Asks a question"),
    Fail("Failed"),
    Work("Working"),

    /** It waits on something long that is not the owner: a build, a CI run. */
    Pending("Pending"),
    Queue("Waits for room"),
    Done("Finished"),

    /** The owner put it off: it is theirs to come back to, after what they have not seen yet. */
    Later("For later"),

    /** Finished, and the owner has opened it since. */
    Seen("Looked at"),
    Idle("Idle"),
    Link("Link"),
    File("File"),
    Term("Terminal"),
    Look("To look at"),
    ;

    /** It waits on the owner: orange. */
    val isOwners: Boolean get() = this == Perm || this == Ask

    val icon: ImageVector
        get() = when (this) {
            Perm -> Lucide.ShieldQuestionMark
            Ask -> Lucide.MessageCircleQuestionMark
            Fail -> Lucide.TriangleAlert
            Work -> Lucide.LoaderCircle
            Pending -> Lucide.Hourglass
            Queue -> Lucide.Clock
            Done, Seen -> Lucide.Check
            Later -> Lucide.Bookmark
            Idle, Term -> Lucide.SquareTerminal
            Link -> Lucide.Link
            File -> Lucide.FileText
            Look -> Lucide.CircleCheck
        }

    companion object {
        /** The most important of [states]: the first in this enum's order. */
        fun top(states: Iterable<OtStateKind>): OtStateKind? = states.minByOrNull { it.ordinal }
    }
}

/** An icon at the design's sizes: 14 in a row or a control, 20 on the phone. */
@Composable
fun OtIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = OtTheme.colors.content05,
    size: Dp = OtTheme.metrics.icon,
    label: String? = null,
) {
    Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = modifier.size(size))
}

/**
 * `<ot-state>`: one glyph for a state, in its colour ([OtStateKind.tint]); working turns. [count] beside it on a folded
 * section. [quiet] is the colour of a plain terminal's glyph (a chosen row's).
 */
@Composable
fun OtState(
    kind: OtStateKind,
    modifier: Modifier = Modifier,
    count: Int? = null,
    label: String = count?.let { "$it ${kind.word.lowercase()}" } ?: kind.word,
    quiet: Color = OtTheme.colors.content05,
) {
    val tint = kind.tint(quiet = quiet)
    val size = if (count != null) {
        OtTheme.metrics.iconSm
    } else {
        OtTheme.metrics.icon
    }
    Row(modifier = modifier.semantics { contentDescription = label }, verticalAlignment = Alignment.CenterVertically) {
        if (kind == OtStateKind.Work) {
            val turn = rememberInfiniteTransition(label = "work")
            val angle by turn.animateFloat(
                initialValue = 0f,
                targetValue = FULL_TURN,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = WORK_TURN_MS, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "angle",
            )
            OtIcon(icon = kind.icon, modifier = Modifier.rotate(angle), tint = tint, size = size)
        } else {
            OtIcon(icon = kind.icon, tint = tint, size = size)
        }
        if (count != null) {
            BasicText(
                text = " $count",
                style = OtTheme.type.small.copy(color = tint, fontFeatureSettings = "tnum"),
            )
        }
    }
}

/**
 * A state's colour, so the eye tells them apart: a permission orange, a question yellow, a failure red, work and what it waits on blue,
 * finished green, put off violet, a link and a file the accent; what was looked at and a plain terminal [quiet].
 */
@Composable
fun OtStateKind.tint(quiet: Color = OtTheme.colors.content05): Color {
    val colors = OtTheme.colors
    return when (this) {
        OtStateKind.Perm -> colors.warning
        OtStateKind.Ask -> colors.attention
        OtStateKind.Fail -> colors.danger
        OtStateKind.Work, OtStateKind.Pending -> colors.info
        OtStateKind.Queue -> colors.content03
        OtStateKind.Done, OtStateKind.Term, OtStateKind.Look -> colors.success
        OtStateKind.Link -> colors.interactive03
        OtStateKind.File -> colors.interactive01
        OtStateKind.Later -> colors.later
        OtStateKind.Seen, OtStateKind.Idle -> quiet
    }
}

/** Otto's mark: a face of two eyes, on the title's colour. */
@Composable
fun OttoMark(
    modifier: Modifier = Modifier,
    size: Dp = OtTheme.metrics.iconLg,
    dim: Boolean = false,
) {
    val face = OtTheme.colors.content01.copy(
        alpha = if (dim) {
            0.6f
        } else {
            1f
        },
    )
    val eyes = OtTheme.colors.background02
    Canvas(modifier.size(size)) {
        // The mark is drawn on a 24 grid, as the design's SVG is.
        val u = this.size.width / MARK_GRID
        drawCircle(
            color = face,
            radius = MARK_FACE_RADIUS * u,
            center = Offset(x = MARK_CENTER * u, y = MARK_CENTER * u),
        )
        for (x in MARK_EYES_X) {
            drawRoundRect(
                color = eyes,
                topLeft = Offset(x = x * u, y = MARK_EYE_TOP * u),
                size = Size(width = MARK_EYE_WIDTH * u, height = MARK_EYE_HEIGHT * u),
                cornerRadius = CornerRadius(x = MARK_EYE_WIDTH / 2 * u, y = MARK_EYE_WIDTH / 2 * u),
            )
        }
    }
}

/**
 * Text cut at its end after [maxLines]. On the computer a text that is cut shows itself whole in a tooltip when the
 * pointer rests on it — the desktop's rule: nothing cut is out of reach. [modifier] is the tooltip's anchor, so a
 * `weight` or an alignment still reaches the parent.
 */
@Composable
fun OtText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
) {
    if (OtTheme.isPhone) {
        BasicText(
            text = text,
            style = style,
            modifier = modifier,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    var isCut by remember(text) { mutableStateOf(false) }
    OtHoverTooltip(text = text, modifier = modifier, isOn = isCut) {
        BasicText(
            text = text,
            style = style,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { layout -> isCut = layout.isCut() },
        )
    }
}

/** Whether the text did not fit: lines over its height or its last line ellipsized. */
private fun TextLayoutResult.isCut(): Boolean {
    if (hasVisualOverflow) {
        return true
    }
    return lineCount > 0 && isLineEllipsized(lineCount - 1)
}

/**
 * Where a tooltip is shown ([OtTooltip] wraps its content in it): on the computer overlay-kit's, after the pointer
 * rests on the content; the phone has no pointer and draws the content alone. A test may provide one that only draws.
 */
val LocalOtTooltip = compositionLocalOf<@Composable (String, @Composable () -> Unit) -> Unit> {
    { text, content -> OtHoverTooltip(text = text, content = content) }
}

/**
 * [content] with [text] in a tooltip under it while the pointer rests on it and [isOn]: overlay-kit's, drawn in the
 * window's own tree. [modifier] goes on the anchor around [content]. The phone draws [content] alone.
 */
@Composable
fun OtHoverTooltip(
    text: String,
    modifier: Modifier = Modifier,
    isOn: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (OtTheme.isPhone) {
        content()
        return
    }
    val hover = remember { MutableInteractionSource() }
    val isHovered by hover.collectIsHoveredAsState()
    var isShown by remember { mutableStateOf(false) }
    LaunchedEffect(isHovered, isOn) {
        isShown = false
        if (isHovered && isOn) {
            delay(TOOLTIP_REST_MS)
            isShown = true
        }
    }
    OverlayTooltip(
        tooltipContent = {
            BasicText(text = text, style = OtTheme.type.small.copy(color = OtTheme.colors.content02))
        },
        modifier = modifier.hoverable(hover),
        isVisible = isShown,
        onVisibilityChange = { isVisible -> isShown = isVisible },
        isToggledByAnchor = false,
        isDismissibleOutside = false,
        placement = OverlayPlacement.Bottom,
        style = otTooltipStyle(),
        content = { content() },
    )
}

/** [content] with [text] as its tooltip where the platform has them. */
@Composable
fun OtTooltip(
    text: String?,
    content: @Composable () -> Unit,
) {
    if (text.isNullOrBlank()) {
        content()
    } else {
        LocalOtTooltip.current(text, content)
    }
}

/**
 * A menu's gesture on the computer: the right button (or a two-finger click). [onMenu] gets where, in the element's own
 * coordinates. A long press, the phone's, is the clickable's own `onLongClick`. It reads the presses itself: on the
 * computer `awaitFirstDown` hears the left button alone.
 */
fun Modifier.otMenuGesture(onMenu: ((Offset) -> Unit)?): Modifier = if (onMenu == null) {
    this
} else {
    pointerInput(onMenu) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val press = event.changes.firstOrNull()
                val isMenuPress = event.type == PointerEventType.Press && event.buttons.isSecondaryPressed
                if (press != null && press.type == PointerType.Mouse && isMenuPress) {
                    press.consume()
                    onMenu(press.position)
                }
            }
        }
    }
}

/** The design's px values that are not a token. */
internal val Hairline = 1.dp

private const val TOOLTIP_REST_MS = 500L
private const val FULL_TURN = 360f
private const val WORK_TURN_MS = 2400
private const val MARK_GRID = 24f
private const val MARK_FACE_RADIUS = 11f
private const val MARK_CENTER = 12f
private val MARK_EYES_X = listOf(7.6f, 13.6f)
private const val MARK_EYE_TOP = 8.4f
private const val MARK_EYE_WIDTH = 2.8f
private const val MARK_EYE_HEIGHT = 6f
