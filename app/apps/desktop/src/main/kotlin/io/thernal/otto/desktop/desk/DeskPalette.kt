package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The entries the palette lists for [query]: those whose label holds it, never the entry that opens the palette. */
internal fun List<DeskEntry>.matching(query: String): List<DeskEntry> {
    val words = query.trim()
    return filter { it.id != PALETTE_ID && (words.isEmpty() || it.label.contains(words, ignoreCase = true)) }
        .sortedBy { it.group.ordinal }
}

/**
 * The ⌘K palette: every [entries] row under its group, its icon, label and shortcut chip, over a dimmed window.
 * Typing filters by label; ↑ and ↓ move, ↩ runs the row and closes, Esc or a click outside closes. An entry that is
 * off stays, greyed, with its reason on a second line.
 */
@Composable
internal fun DeskPalette(
    entries: List<DeskEntry>,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    val list = rememberLazyListState()
    val shown = remember(entries, query) { entries.matching(query) }
    val colors = DsTheme.colors
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(selected) { list.scrollToItem((selected - 2).coerceAtLeast(0)) }

    fun run(entry: DeskEntry?) {
        if (entry != null && entry.isEnabled) {
            onClose()
            entry.run()
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SCRIM)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClose),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .padding(top = TOP, start = DsTheme.space.space16, end = DsTheme.space.space16)
                .widthIn(max = WIDTH)
                .fillMaxWidth()
                .heightIn(max = HEIGHT)
                .clip(DsTheme.rounding.radiusMd)
                .background(colors.background02)
                .border(DsTheme.borderWidth.outline, colors.border01, DsTheme.rounding.radiusMd)
                .semantics { contentDescription = "Keyboard shortcuts and actions" }
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = {}),
        ) {
            BasicTextField(
                value = query,
                onValueChange = {
                    query = it
                    selected = 0
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DsTheme.space.space16, vertical = DsTheme.space.space12)
                    .focusRequester(focus)
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) {
                            return@onPreviewKeyEvent false
                        }
                        when (event.key) {
                            Key.DirectionDown -> selected = (selected + 1).coerceAtMost((shown.size - 1).coerceAtLeast(0))
                            Key.DirectionUp -> selected = (selected - 1).coerceAtLeast(0)
                            Key.Enter, Key.NumPadEnter -> run(shown.getOrNull(selected))
                            Key.Escape -> onClose()
                            else -> return@onPreviewKeyEvent false
                        }
                        true
                    },
                textStyle = DsTheme.typography.bodyLg.copy(color = colors.content01),
                singleLine = true,
                cursorBrush = SolidColor(colors.content01),
                decorationBox = { field ->
                    Box {
                        if (query.isEmpty()) {
                            DsText(text = "Type an action", style = DsTheme.typography.bodyLg, color = colors.content03, maxLines = 1)
                        }
                        field()
                    }
                },
            )
            Box(modifier = Modifier.fillMaxWidth().background(colors.border01).padding(top = DsTheme.borderWidth.outline))
            if (shown.isEmpty()) {
                DsText(
                    text = "No match — try other words",
                    modifier = Modifier.padding(DsTheme.space.space16),
                    style = DsTheme.typography.label,
                    color = colors.content02,
                )
            }
            LazyColumn(state = list, modifier = Modifier.padding(DsTheme.space.space8)) {
                itemsIndexed(shown, key = { _, entry -> entry.id }) { index, entry ->
                    if (index == 0 || shown[index - 1].group != entry.group) {
                        DsText(
                            text = entry.group.label,
                            modifier = Modifier.padding(start = DsTheme.space.space8, top = DsTheme.space.space8, bottom = DsTheme.space.space4),
                            style = DsTheme.typography.caption,
                            color = colors.content02,
                            maxLines = 1,
                        )
                    }
                    DeskPaletteRow(entry = entry, isSelected = index == selected, onPress = { run(entry) })
                }
            }
        }
    }
}

@Composable
private fun DeskPaletteRow(
    entry: DeskEntry,
    isSelected: Boolean,
    onPress: () -> Unit,
) {
    val colors = DsTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DsTheme.rounding.radiusXs)
            .background(if (isSelected) colors.background03 else Color.Transparent)
            .pointerHoverIcon(if (entry.isEnabled) PointerIcon.Hand else PointerIcon.Default)
            .clickable(enabled = entry.isEnabled, onClick = onPress)
            .padding(horizontal = DsTheme.space.space8, vertical = DsTheme.space.space6)
            .alpha(if (entry.isEnabled) 1f else DsTheme.metrics.opacityQuiet),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = entry.icon, contentDescription = null, size = DsTheme.size.iconMd, tint = colors.content02)
        Column(modifier = Modifier.weight(1f)) {
            DsText(text = entry.label, style = DsTheme.typography.label, color = colors.content01, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!entry.isEnabled && entry.reason != null) {
                DsText(text = entry.reason, style = DsTheme.typography.caption, color = colors.content02, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        entry.chord?.let { DeskKeyChip(text = it.label()) }
    }
}

private val SCRIM = Color.Black.copy(alpha = 0.4f)
private val WIDTH = 560.dp
private val HEIGHT = 480.dp
private val TOP = 72.dp
