package io.thernal.otto.desktop.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleUser
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtBar
import io.thernal.otto.core.designsystem.components.ot.OtBarTitle
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme

/**
 * A new agent: its task in a page's own room, as long as the owner writes it, and under it where it opens. Enter starts
 * a new line; Command and Enter start the agent.
 */
@Composable
fun NewAgentPage(data: HomeData, state: HomeState, controller: HomeController, modifier: Modifier = Modifier) {
    val colors = OtTheme.colors
    val draft = state.draft
    val account = chosenAccount(draft, data)
    val canStart = draft.path != null && !draft.isStarting
    val start = { if (canStart) controller.startAgent(state.draft, account?.name) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(modifier.fillMaxSize()) {
        OtBar {
            OtBarTitle("New agent")
            Spacer(Modifier.weight(1f))
            StatsKey(state)
        }
        Column(
            Modifier.fillMaxSize().padding(OtSpace.s24).widthIn(max = PAGE_WIDTH).align(Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(OtSpace.s12),
        ) {
            val shape = RoundedCornerShape(OtTheme.metrics.radiusMd)
            val style = OtTheme.type.read.copy(color = colors.content01)
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .heightIn(min = TASK_LEAST)
                    .clip(shape)
                    .background(colors.background03)
                    .border(1.dp, colors.border02, shape)
                    .verticalScroll(rememberScrollState())
                    .padding(OtSpace.s16),
            ) {
                if (draft.task.isEmpty()) {
                    BasicText("What should it do?", style = style.copy(color = colors.content05))
                }
                BasicTextField(
                    value = draft.task,
                    onValueChange = { state.draft = state.draft.copy(task = it) },
                    textStyle = style,
                    cursorBrush = SolidColor(colors.content01),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TASK_LEAST - OtSpace.s16 * 2)
                        .focusRequester(focus)
                        .onPreviewKeyEvent { event ->
                            val isStart = event.key == Key.Enter && (event.isMetaPressed || event.isCtrlPressed)
                            if (isStart && event.type == KeyEventType.KeyDown) start()
                            isStart
                        },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(OtSpace.s8), verticalAlignment = Alignment.CenterVertically) {
                val computer = data.devices.firstOrNull { !it.isHere && it.id == draft.macId }?.name
                val project = draft.project?.let { name -> data.group(groupKey(draft.macId, name))?.name ?: projectName(name) }
                val part = draft.path?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it != project }
                DraftKey(
                    label = listOfNotNull(computer, project, part).joinToString(" · ").ifEmpty { "Choose a project" },
                    icon = Lucide.Folder,
                    part = DraftPart.Project,
                    state = state,
                )
                if (account != null) {
                    val used = account.fiveHours?.let { " · $it%" }.orEmpty()
                    DraftKey(account.name + used, Lucide.CircleUser, DraftPart.Account, state)
                }
                DraftKey(placeOf(draft), Lucide.GitBranch, DraftPart.Place, state)
                Spacer(Modifier.weight(1f))
                OtButton(
                    if (draft.isStarting) "Starting…" else "Start",
                    onClick = { start() },
                    emphasis = OtEmphasis.Primary,
                    enabled = canStart,
                    tooltip = HomeChords.Done.after(if (draft.path == null) "Choose a project first" else "Start the agent"),
                )
            }
        }
    }
}

/** A choice of the agent being written: what it is now; its menu opens under it. */
@Composable
private fun DraftKey(label: String, icon: ImageVector, part: DraftPart, state: HomeState) {
    val at = remember { arrayOf(Offset.Zero) }
    OtButton(
        label,
        onClick = { state.menu = HomeMenu.Draft(IntOffset(at[0].x.toInt(), at[0].y.toInt()), part) },
        icon = icon,
        emphasis = OtEmphasis.Secondary,
        modifier = Modifier.onGloballyPositioned { at[0] = it.positionInWindow() + Offset(0f, it.size.height.toFloat()) },
    )
}

private fun placeOf(draft: AgentDraft): String = when (draft.isInWorktree) {
    null -> "Automatic"
    true -> "New worktree"
    false -> "Checkout"
}

private val PAGE_WIDTH = 760.dp
private val TASK_LEAST = 240.dp
