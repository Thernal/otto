package io.thernal.otto.desktop.desk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.choices.DsChoices
import io.thernal.otto.core.designsystem.components.choices.DsChoicesCallbacks
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.field.DsTextFieldKind
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch

/**
 * A new agent is a new chat: what is said of this start, the options as a row of keys above the input or by "/" in it,
 * and an optional first message. ↑ ↓ move through a raised list, ↩ picks, Esc puts it away, ⇥ goes on, and the command
 * key with ↩ starts.
 */
@Composable
internal fun DeskNewAgentPane(
    chat: DeskNewAgent,
    actions: DeskNewAgentActions,
    ui: DeskUi,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val space = DsTheme.space
    val focusManager = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    val slash = chat.slashOptions
    val picker = chat.picker
    val count = picker?.let { chat.choiceValues(it).size } ?: slash.size
    var cursor by remember(picker, chat.draft) { mutableStateOf(picker?.let(chat::chosenIndex) ?: 0) }
    var isNamingBranch by remember { mutableStateOf(false) }
    // The input takes the keys as the chat opens, after the column took them for the press that opened it.
    LaunchedEffect(chat.page, ui.columnRequests) {
        withFrameNanos {}
        focus.requestFocus()
    }
    val start = { scope.launch { actions.onStart() } }
    val choose = { index: Int ->
        if (picker != null) {
            actions.onChoose(index)
            focus.requestFocus()
        } else {
            slash.getOrNull(index)?.let(actions.onOpen)
        }
        Unit
    }
    val onKey = { event: KeyEvent ->
        val isEnter = event.key == Key.Enter || event.key == Key.NumPadEnter
        when {
            event.type != KeyEventType.KeyDown -> false
            isEnter && event.isCommandPressed() -> {
                start()
                true
            }
            event.isCommandPressed() -> false
            event.key == Key.Tab -> {
                focusManager.moveFocus(if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next)
                true
            }
            event.key == Key.Escape && picker != null -> {
                actions.onDismissPicker()
                focus.requestFocus()
                true
            }
            event.key == Key.Escape && slash.isNotEmpty() -> {
                actions.onDraft("")
                true
            }
            // A typed branch name is already chosen: ↩ puts the list away.
            isEnter && isNamingBranch && picker != null -> {
                actions.onDismissPicker()
                focus.requestFocus()
                true
            }
            count == 0 -> false
            event.key == Key.DirectionDown -> {
                cursor = (cursor + 1) % count
                true
            }
            event.key == Key.DirectionUp -> {
                cursor = (cursor + count - 1) % count
                true
            }
            isEnter -> {
                choose(cursor.coerceIn(0, count - 1))
                true
            }
            else -> false
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DsTheme.colors.background01)
            .onPreviewKeyEvent(onKey),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().height(DsTheme.frame.barTop).padding(horizontal = space.space16),
            verticalArrangement = Arrangement.Center,
        ) {
            DsText(text = "New agent", style = DsTheme.typography.heading, maxLines = 1)
            DsText(
                text = listOfNotNull(chat.folderName, chat.model.name).joinToString(" · "),
                style = DsTheme.typography.caption,
                color = DsTheme.colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = space.space16, vertical = space.space12),
            verticalArrangement = Arrangement.spacedBy(space.space12),
        ) {
            chat.toNews().forEach { news ->
                DeskNewSay(news = news, onRetry = { scope.launch { actions.onRetry() } })
            }
        }
        chat.notice?.let {
            DeskNoticeLine(notice = it, onRetry = {}, onDismiss = actions.onDismissNotice)
        }
        if (picker != null) {
            DsChoices(
                question = picker.title,
                choices = chat.toChoices(picker).toImmutableList(),
                selected = cursor.takeIf { count > 0 },
                pickLabel = "",
                callbacks = DsChoicesCallbacks(onSelect = choose, onEscape = actions.onDismissPicker),
                hint = "↑ ↓ ${enterName()} pick · Esc close",
                density = DsDensity.Desk,
            )
            if (picker == DeskNewOption.Branch) {
                val branch = rememberUpdatedState(chat.branch)
                DsTextField(
                    text = branch,
                    onChange = actions.onBranch,
                    modifier = Modifier
                        .padding(horizontal = space.space16)
                        .onFocusChanged { isNamingBranch = it.hasFocus },
                    label = "Or name a branch",
                    kind = DsTextFieldKind.Path,
                )
            }
        } else if (slash.isNotEmpty()) {
            DeskNewSlashMenu(chat = chat, selected = cursor, onSelect = choose)
        }
        DeskNewOptions(chat = chat, onOpen = actions.onOpen)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = space.space16, vertical = space.space4),
            horizontalArrangement = Arrangement.spacedBy(space.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val draft = rememberUpdatedState(chat.draft)
            DsTextField(
                text = draft,
                onChange = actions.onDraft,
                modifier = Modifier.weight(1f).focusRequester(focus),
                placeholder = "First message, or / for options",
                maxLines = DRAFT_LINES,
            )
            DeskTip(text = "Start  ${DeskChord(Key.Enter).label()}") {
                DsButton(
                    onClick = { start() },
                    size = DsButtonSize.small,
                    enabled = chat.canStart,
                    isBusy = chat.isStarting,
                ) {
                    DsText(text = if (chat.isStarting) "Starting…" else "Start")
                }
            }
        }
        DsText(
            text = "/ options · Tab next · ${DeskChord(Key.Enter).label()} start",
            modifier = Modifier.padding(start = space.space16, end = space.space16, bottom = space.space12),
            style = DsTheme.typography.caption,
            color = DsTheme.colors.content03,
        )
    }
}

private const val DRAFT_LINES = 4
