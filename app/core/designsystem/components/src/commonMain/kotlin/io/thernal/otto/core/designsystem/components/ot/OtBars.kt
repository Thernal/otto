package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A hairline along the top of what this modifies. */
fun Modifier.otTopRule(color: androidx.compose.ui.graphics.Color): Modifier = drawBehind {
    drawLine(
        color = color,
        start = Offset(x = 0f, y = 0f),
        end = Offset(x = size.width, y = 0f),
        strokeWidth = 1.dp.toPx(),
    )
}

/** A hairline along the bottom of what this modifies. */
fun Modifier.otBottomRule(color: androidx.compose.ui.graphics.Color): Modifier = drawBehind {
    drawLine(
        color = color,
        start = Offset(x = 0f, y = size.height - 0.5.dp.toPx()),
        end = Offset(x = size.width, y = size.height - 0.5.dp.toPx()),
        strokeWidth = 1.dp.toPx(),
    )
}

/** `<ot-bar>`: the bar over the middle of the window, 44 high, a hairline under it. */
@Composable
fun OtBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(OtTheme.metrics.bar)
            .otBottomRule(OtTheme.colors.border01)
            .padding(horizontal = OtSpace.s8),
        horizontalArrangement = Arrangement.spacedBy(OtSpace.s2),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A bar's title: the page's name. */
@Composable
fun OtBarTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    OtText(
        text = text,
        style = OtTheme.type.body.copy(color = OtTheme.colors.content01, fontWeight = OtType.Semibold),
        modifier = modifier.padding(horizontal = OtSpace.s8).widthIn(min = 72.dp),
    )
}

/** A bar's quiet words: a branch, a file's path. */
@Composable
fun OtBarMeta(
    text: String,
    modifier: Modifier = Modifier,
    isMono: Boolean = true,
) {
    val type = OtTheme.type
    OtText(
        text = text,
        style = (
            if (isMono) {
                type.code.copy(
                    fontSize = type.small.fontSize,
                )
            } else {
                type.small
            }
            ).copy(color = OtTheme.colors.content05),
        modifier = modifier.padding(horizontal = OtSpace.s8),
    )
}

/** `<ot-app-bar>`: the phone's top, the way back and the name only; the status bar is over its ground. */
@Composable
fun OtAppBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    isMono: Boolean = false,
    end: @Composable RowScope.() -> Unit = {},
) {
    val type = OtTheme.type
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .defaultMinSize(minHeight = OtTheme.metrics.bar)
            .padding(horizontal = OtSpace.s4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            OtIconButton(icon = Lucide.ChevronLeft, label = "Back", onClick = onBack)
        }
        OtText(
            text = title,
            style = (
                if (isMono) {
                    type.code
                } else if (onBack != null) {
                    type.read
                } else {
                    type.title
                }
                ).copy(
                color = OtTheme.colors.content01,
                fontWeight = OtType.Semibold,
            ),
            maxLines = 2,
            modifier = Modifier.weight(
                1f,
            ).padding(
                start = if (onBack != null) {
                    OtSpace.s4
                } else {
                    OtSpace.s12
                },
                end = OtSpace.s12,
            ),
        )
        end()
    }
}

/** One of a bar's actions: its word, how loud, what it does. */
data class OtAction(
    val label: String,
    val emphasis: OtEmphasis,
    val onClick: () -> Unit,
    val isDanger: Boolean = false,
)

/**
 * Actions side by side: the primary takes twice the room of the others, as `<ot-action-bar>` and a question's answers
 * lay them out.
 */
@Composable
fun OtActions(
    actions: List<OtAction>,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OtSpace.s8)) {
        actions.forEach { action ->
            OtButton(
                label = action.label,
                onClick = action.onClick,
                emphasis = action.emphasis,
                isDanger = action.isDanger,
                modifier = Modifier.weight(
                    if (action.emphasis == OtEmphasis.Primary) {
                        2f
                    } else {
                        1f
                    },
                ),
            )
        }
    }
}

/** `<ot-action-bar>`: the phone's actions, at the bottom over the keys or the places. */
@Composable
fun OtActionBar(
    actions: List<OtAction>,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(OtTheme.colors.background01)
            .otTopRule(OtTheme.colors.border01)
            .padding(horizontal = OtSpace.s12, vertical = OtSpace.s8),
    ) {
        OtActions(actions)
    }
}

/** A place at the phone's bottom: its glyph, its word, a count on the glyph (orange when it waits on the owner). */
data class OtPlace(
    val label: String,
    val icon: @Composable (isCurrent: Boolean) -> Unit,
    val isCurrent: Boolean,
    val onClick: () -> Unit,
    val count: Int = 0,
    val isHot: Boolean = false,
)

/** `<ot-tab-bar>`: the phone's places; its ground goes on under the system's navigation, the places stay above it. */
@Composable
fun OtTabBar(
    places: List<OtPlace>,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background01)
            .otTopRule(colors.border01)
            .navigationBarsPadding(),
    ) {
        places.forEach { place ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = OtTheme.metrics.bar)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClick = place.onClick,
                    )
                    .padding(vertical = OtSpace.s4),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(space = OtSpace.s2, alignment = Alignment.CenterVertically),
            ) {
                Box {
                    place.icon(place.isCurrent)
                    if (place.count > 0) {
                        Box(
                            modifier = Modifier
                                .offset(x = OtSpace.s14, y = -OtSpace.s4)
                                .size(OtTheme.metrics.iconLg)
                                .clip(CircleShape)
                                .background(
                                    if (place.isHot) {
                                        colors.warning
                                    } else {
                                        colors.content05
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                text = place.count.toString(),
                                style = OtTheme.type.caption.copy(
                                    color = colors.background01,
                                    fontWeight = OtType.Semibold,
                                    textAlign = TextAlign.Center,
                                ),
                            )
                        }
                    }
                }
                BasicText(
                    text = place.label,
                    style = OtTheme.type.caption.copy(
                        color = if (place.isCurrent) {
                            colors.content01
                        } else {
                            colors.content05
                        },
                        fontSize = 11.sp,
                    ),
                )
            }
        }
    }
}

/**
 * A key the phone lacks: its word, or a glyph. [isHeld]: it is down for the next one, as Ctrl is. [isRepeated]: it goes
 * on while the finger stays, as an arrow does.
 */
data class OtKey(
    val label: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val isHeld: Boolean = false,
    val isRepeated: Boolean = false,
)

/**
 * `<ot-key-bar>`: under a terminal on the phone, the keys a phone lacks. [keys] are a row that scrolls; [end] stay at
 * the right.
 */
@Composable
fun OtKeyBar(
    keys: List<OtKey>,
    modifier: Modifier = Modifier,
    end: List<OtKey> = emptyList(),
) {
    val colors = OtTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background01)
            .otTopRule(colors.border01)
            .padding(vertical = OtSpace.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = OtSpace.s8),
            horizontalArrangement = Arrangement.spacedBy(OtSpace.s4),
        ) {
            keys.forEach { key -> OtKeyCap(key = key) }
        }
        if (end.isNotEmpty()) {
            Row(
                modifier = Modifier.padding(end = OtSpace.s8),
                horizontalArrangement = Arrangement.spacedBy(OtSpace.s4),
            ) {
                end.forEach { key -> OtKeyCap(key = key) }
            }
        }
    }
}

@Composable
private fun OtKeyCap(
    key: OtKey,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val metrics = OtTheme.metrics
    val shape = RoundedCornerShape(metrics.radiusSm)
    val haptics = LocalHapticFeedback.current
    val press by rememberUpdatedState {
        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
        key.onClick()
    }
    val ink = if (key.isHeld) {
        colors.contentOnAccent
    } else {
        colors.content02
    }
    Box(
        modifier = modifier
            .height(metrics.control)
            .widthIn(min = metrics.control)
            .clip(shape)
            .background(
                color = if (key.isHeld) {
                    colors.interactive01
                } else {
                    colors.overlay05
                },
                shape = shape,
            )
            .then(
                if (key.isRepeated) {
                    Modifier
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            onClick {
                                press()
                                true
                            }
                        }
                        .pointerInput(Unit) { repeatWhileHeld { press() } }
                } else {
                    Modifier.clickable(role = Role.Button, onClick = { press() })
                },
            )
            .padding(horizontal = OtSpace.s10),
        contentAlignment = Alignment.Center,
    ) {
        if (key.icon != null) {
            OtIcon(icon = key.icon, tint = ink, label = key.label)
        } else {
            BasicText(
                text = key.label,
                style = OtTheme.type.code.copy(fontSize = OtTheme.type.small.fontSize, color = ink),
                maxLines = 1,
            )
        }
    }
}

/** Once as the finger comes down, then again and again after a moment, until it leaves or the row scrolls away. */
private suspend fun PointerInputScope.repeatWhileHeld(onPress: () -> Unit) {
    coroutineScope {
        detectTapGestures(
            onPress = {
                var isRepeating = false
                val repeating = launch {
                    delay(REPEAT_AFTER)
                    isRepeating = true
                    while (true) {
                        onPress()
                        delay(REPEAT_EVERY)
                    }
                }
                val isReleased = tryAwaitRelease()
                repeating.cancel()
                if (isReleased && !isRepeating) {
                    onPress()
                }
            },
        )
    }
}

private val REPEAT_AFTER = 350.milliseconds
private val REPEAT_EVERY = 70.milliseconds

/**
 * `<ot-meter>`: a name, a bar, the value and what is said at its end; orange from 85 %. [isStacked] (the computer's
 * column) puts the name, [end] and the value on a line — the value last, so the numbers stand in one column at the
 * right — and the bar under them, the bar the column's whole width.
 */
@Composable
fun OtMeter(
    name: String,
    percent: Int,
    value: String,
    modifier: Modifier = Modifier,
    end: String? = null,
    isNarrow: Boolean = false,
    valueWidth: androidx.compose.ui.unit.Dp? = null,
    isStacked: Boolean = !OtTheme.isPhone,
) {
    if (isStacked) {
        StackedMeter(name = name, percent = percent, value = value, end = end, modifier = modifier)
        return
    }
    val colors = OtTheme.colors
    val isPhone = OtTheme.isPhone
    val isHot = percent >= HOT_PERCENT
    val small = OtTheme.type.small
    Row(
        modifier = modifier.fillMaxWidth().heightIn(
            min = if (isPhone) {
                26.dp
            } else {
                20.dp
            },
        ),
        horizontalArrangement = Arrangement.spacedBy(OtSpace.s8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OtText(
            text = name,
            style = small.copy(color = colors.content05),
            modifier = Modifier.width(
                if (isPhone) {
                    64.dp
                } else {
                    52.dp
                },
            ),
        )
        MeterBar(percent = percent, modifier = Modifier.weight(1f))
        BasicText(
            text = value,
            style = small.copy(
                color = if (isHot) {
                    meterTint(percent)
                } else {
                    colors.content02
                },
                fontFeatureSettings = OtType.TABULAR,
                textAlign = TextAlign.End,
            ),
            maxLines = 1,
            modifier = Modifier.width(valueWidth ?: meterValueWidth(isNarrow = isNarrow, isPhone = isPhone)),
        )
        if (end != null) {
            MeterEnd(end = end)
        }
    }
}

@Composable
private fun StackedMeter(
    name: String,
    percent: Int,
    value: String,
    end: String?,
    modifier: Modifier,
) {
    val colors = OtTheme.colors
    val small = OtTheme.type.small
    val isHot = percent >= HOT_PERCENT
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = OtSpace.s2),
        verticalArrangement = Arrangement.spacedBy(OtSpace.s4),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(OtSpace.s8), verticalAlignment = Alignment.CenterVertically) {
            OtText(text = name, style = small.copy(color = colors.content05), modifier = Modifier.weight(1f))
            if (end != null) {
                MeterEnd(end = end)
            }
            BasicText(
                text = value,
                style = small.copy(
                    color = if (isHot) {
                        meterTint(percent)
                    } else {
                        colors.content02
                    },
                    fontFeatureSettings = OtType.TABULAR,
                    textAlign = TextAlign.End,
                ),
                maxLines = 1,
                modifier = Modifier.widthIn(min = StackedValueWidth),
            )
        }
        MeterBar(percent = percent, modifier = Modifier.fillMaxWidth())
    }
}

/** A meter's bar: grey, orange from 85 %. */
@Composable
private fun MeterBar(
    percent: Int,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    Box(
        modifier
            .height(OtSpace.s4)
            .clip(RoundedCornerShape(OtSpace.s2))
            .background(colors.overlay(TRACK_PERCENT)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(percent.coerceIn(0, FULL_PERCENT) / FULL_PERCENT.toFloat())
                .height(OtSpace.s4)
                .clip(RoundedCornerShape(OtSpace.s2))
                .background(meterTint(percent)),
        )
    }
}

/**
 * A meter's colour, by how full it is, so the eye tells a quiet computer from a busy one: green under
 * [CALM_PERCENT], yellow to [HOT_PERCENT], orange to [FULL_SOON_PERCENT], red above.
 */
@Composable
fun meterTint(percent: Int): Color {
    val colors = OtTheme.colors
    return when {
        percent < CALM_PERCENT -> colors.success
        percent < HOT_PERCENT -> colors.attention
        percent < FULL_SOON_PERCENT -> colors.warning
        else -> colors.danger
    }
}

/** What a meter's end says (when it starts again), in a column of its own width. */
@Composable
private fun MeterEnd(end: String) {
    BasicText(
        text = end,
        style = OtTheme.type.small.copy(
            color = OtTheme.colors.content05,
            fontFeatureSettings = OtType.TABULAR,
            textAlign = TextAlign.End,
        ),
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.widthIn(
            min = if (OtTheme.isPhone) {
                40.dp
            } else {
                38.dp
            },
        ),
    )
}

private fun meterValueWidth(
    isNarrow: Boolean,
    isPhone: Boolean,
): androidx.compose.ui.unit.Dp {
    return when {
        isNarrow && isPhone -> 38.dp
        isNarrow -> 32.dp
        isPhone -> 104.dp
        else -> 92.dp
    }
}

/** `<ot-meter-group>`: a computer's or an account's meters under its name; [note] a line under them, or offline. */
@Composable
fun OtMeterGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        OtText(
            text = title,
            style = OtTheme.type.body.copy(color = OtTheme.colors.content01, fontWeight = OtType.Medium),
            maxLines = 2,
            modifier = Modifier.padding(bottom = OtSpace.s2),
        )
        content()
    }
}

/** A meter group's note: a glyph, words, a number at the end. */
@Composable
fun OtMeterNote(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    end: String? = null,
) {
    val colors = OtTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().padding(top = OtSpace.s2),
        horizontalArrangement = Arrangement.spacedBy(OtSpace.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            OtIcon(icon = icon, size = OtTheme.metrics.iconSm)
        }
        OtText(text = text, style = OtTheme.type.small.copy(color = colors.content05), modifier = Modifier.weight(1f))
        if (end != null) {
            BasicText(
                text = end,
                style = OtTheme.type.small.copy(color = colors.content05, fontFeatureSettings = OtType.TABULAR),
            )
        }
    }
}

/**
 * A heading over a group of rows or meters: small, medium, quiet; [end] at its right ("Resets"). [isOverMeters] puts
 * [end] over the stacked meters' ends, which stand left of their values.
 */
@Composable
fun OtHeading(
    text: String,
    modifier: Modifier = Modifier,
    end: String? = null,
    isOverMeters: Boolean = false,
) {
    val colors = OtTheme.colors
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OtText(
            text = text,
            style = OtTheme.type.small.copy(color = colors.content05, fontWeight = OtType.Medium),
            modifier = Modifier.weight(1f),
        )
        if (end != null) {
            BasicText(
                text = end,
                style = OtTheme.type.small.copy(color = colors.content05, fontWeight = FontWeight.W400),
            )
            if (isOverMeters) {
                Spacer(Modifier.width(StackedValueWidth + OtSpace.s8))
            }
        }
    }
}

/** A stacked meter's value is at least this wide: every percentage fits, so the ends before them line up. */
private val StackedValueWidth = 32.dp

/** A meter turns orange from here: what is nearly spent. */
const val HOT_PERCENT = 85
private const val CALM_PERCENT = 60
private const val FULL_SOON_PERCENT = 95
private const val FULL_PERCENT = 100

/** The empty part of a meter: `--overlay-14`, seen without being read. */
private const val TRACK_PERCENT = 14
