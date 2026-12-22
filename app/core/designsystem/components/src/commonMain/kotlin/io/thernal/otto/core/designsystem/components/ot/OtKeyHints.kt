package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType
import io.thernal.otto.core.designsystem.overlay.api.presentation.host.OverlayLayerPlugin
import kotlin.math.roundToInt

/** Where a key stands on what it presses: at the [Foot] of a button, at the [End] of a row or a tab. */
enum class OtKeyHintPlace {
    Foot,
    End,
}

/**
 * The keys of what is on the screen, shown together while the command key is held: every [otKeyHint] tells it where it
 * is, [OtKeyHintPlugin] draws them above the window's content.
 */
@Stable
class OtKeyHints {
    var isShown by mutableStateOf(false)
    internal val marks = mutableStateMapOf<Any, OtKeyMark>()

    internal fun place(
        owner: Any,
        mark: OtKeyMark,
    ) {
        if (marks[owner] != mark) {
            marks[owner] = mark
        }
    }

    internal fun forget(owner: Any) {
        marks.remove(owner)
    }
}

/** A key on the screen: its [keys] as the system writes them, and the [bounds] of what it presses, in the window. */
internal data class OtKeyMark(
    val keys: String,
    val place: OtKeyHintPlace,
    val bounds: Rect,
)

/** The window's keys; none on the phone, where no key is held. */
val LocalOtKeyHints = staticCompositionLocalOf<OtKeyHints?> { null }

/** Shows [keys] (`⌘T`) on this while the command key is held. `null` shows nothing. */
fun Modifier.otKeyHint(
    keys: String?,
    place: OtKeyHintPlace = OtKeyHintPlace.Foot,
): Modifier {
    return if (keys == null) {
        this
    } else {
        this then KeyHintElement(keys = keys, place = place)
    }
}

private data class KeyHintElement(
    val keys: String,
    val place: OtKeyHintPlace,
) : ModifierNodeElement<KeyHintNode>() {
    override fun create(): KeyHintNode = KeyHintNode(keys = keys, place = place)

    override fun update(node: KeyHintNode) {
        node.say(keys = keys, place = place)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "otKeyHint"
        properties["keys"] = keys
    }
}

private class KeyHintNode(
    private var keys: String,
    private var place: OtKeyHintPlace,
) : Modifier.Node(),
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {
    private var hints: OtKeyHints? = null
    private var bounds: Rect? = null

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        hints = currentValueOf(LocalOtKeyHints)
        val seen = coordinates.boundsInRoot()
        val isSeen =
            seen.width >= coordinates.size.width * SEEN_SHARE && seen.height >= coordinates.size.height * SEEN_SHARE
        bounds = seen.takeIf { isSeen && !it.isEmpty }
        tell()
    }

    override fun onDetach() {
        hints?.forget(this)
        bounds = null
    }

    fun say(
        keys: String,
        place: OtKeyHintPlace,
    ) {
        this.keys = keys
        this.place = place
        tell()
    }

    private fun tell() {
        val at = bounds
        if (at == null) {
            hints?.forget(this)
        } else {
            hints?.place(owner = this, mark = OtKeyMark(keys = keys, place = place, bounds = at))
        }
    }
}

/**
 * Draws the [hints] over the window while they are shown: overlay-kit's layer for what is the app's own. It listens to
 * no pointer, so a click goes to what a key stands on.
 */
class OtKeyHintPlugin(private val hints: OtKeyHints) : OverlayLayerPlugin {
    override val key: String = "key-hints"

    @Composable
    override fun Provide(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalOtKeyHints provides hints) { content() }
    }

    @Composable
    override fun BoxScope.Render() {
        val alpha by animateFloatAsState(
            targetValue = if (hints.isShown) {
                1f
            } else {
                0f
            },
            animationSpec = tween(durationMillis = HINT_MS),
        )
        if (hints.isShown || alpha > 0f) {
            KeyMarks(hints = hints, modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha })
        }
    }
}

@Composable
private fun KeyMarks(
    hints: OtKeyHints,
    modifier: Modifier = Modifier,
) {
    val marks = hints.marks.entries.map { (owner, mark) -> owner to mark }
    Layout(
        content = {
            marks.forEach { (owner, mark) ->
                key(owner) { OtKeycap(keys = mark.keys) }
            }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val caps = measurables.map { it.measure(Constraints()) }
        val edge = OtSpace.s4.roundToPx()
        // A row of two lines has its key on the first, over the time it ends in.
        val line = OneLine.toPx()
        layout(width = constraints.maxWidth, height = constraints.maxHeight) {
            caps.forEachIndexed { index, cap ->
                val mark = marks[index].second
                val bounds = mark.bounds
                val (x, y) = when (mark.place) {
                    OtKeyHintPlace.Foot ->
                        bounds.center.x - cap.width / 2f to bounds.bottom - cap.height / 2f

                    OtKeyHintPlace.End ->
                        bounds.right - cap.width - edge to bounds.top + minOf(
                            a = bounds.height,
                            b = line,
                        ) / 2f - cap.height / 2f
                }
                cap.place(
                    x = x.roundToInt().coerceIn(edge, maxOf(a = edge, b = constraints.maxWidth - cap.width - edge)),
                    y = y.roundToInt().coerceIn(edge, maxOf(a = edge, b = constraints.maxHeight - cap.height - edge)),
                )
            }
        }
    }
}

/** A key as the system writes it, on the chip that lies on what floats. */
@Composable
private fun OtKeycap(keys: String) {
    val colors = OtTheme.colors
    val shape = RoundedCornerShape(OtTheme.metrics.radiusXs)
    BasicText(
        text = keys,
        style = OtTheme.type.small.copy(color = colors.content01, fontWeight = OtType.Medium),
        maxLines = 1,
        modifier = Modifier
            .background(color = colors.background07, shape = shape)
            .border(width = Hairline, color = colors.overlay25, shape = shape)
            .padding(horizontal = OtSpace.s6, vertical = OtSpace.s2),
    )
}

/** Less of it than this in sight (scrolled half away), and its key is not shown. */
private const val SEEN_SHARE = 0.6f
private const val HINT_MS = 120
private val OneLine = 32.dp
