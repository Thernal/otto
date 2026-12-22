package io.thernal.otto.desktop.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.ot.OtBar
import io.thernal.otto.core.designsystem.components.ot.OtBarTitle
import io.thernal.otto.core.designsystem.components.ot.OtButton
import io.thernal.otto.core.designsystem.components.ot.OtCheckbox
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtHeading
import io.thernal.otto.core.designsystem.components.ot.OtText
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType

/** The worktrees of every repo, those that can go ticked; Clean removes the ticked ones. */
@Composable
fun TreesPage(controller: HomeController, data: HomeData, state: HomeState, modifier: Modifier = Modifier) {
    val trees = controller.trees
    val ticked = remember(trees) { mutableStateListOf<String>().apply { addAll(trees.orEmpty().filter { it.canGo }.map { it.path }) } }
    val bytes = trees.orEmpty().filter { it.path in ticked }.sumOf { it.bytes }
    Column(modifier.fillMaxSize()) {
        OtBar {
            OtBarTitle("Worktrees", Modifier.weight(1f))
            StatsKey(state)
        }
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = PAGE_WIDTH).fillMaxWidth().padding(horizontal = OtSpace.s32, vertical = OtSpace.s24)) {
                OtHeading("Worktrees", Modifier.padding(start = OtSpace.s4, bottom = OtSpace.s6))
                when {
                    trees == null -> Quiet("Reading the worktrees")
                    trees.isEmpty() -> Quiet("No worktree")
                    else -> trees.forEach { tree ->
                        TreeRow(tree, isTicked = tree.path in ticked) {
                            if (tree.path in ticked) ticked.remove(tree.path) else ticked.add(tree.path)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(OtSpace.s16), horizontalArrangement = Arrangement.End) {
            Spacer(Modifier.weight(1f))
            OtButton(
                when {
                    controller.isCleaning -> "Cleaning"
                    ticked.isEmpty() -> "Clean"
                    else -> "Clean ${sizeOf(bytes)}"
                },
                onClick = { controller.clean(ticked.toList()) },
                emphasis = OtEmphasis.Primary,
                enabled = ticked.isNotEmpty() && !controller.isCleaning,
            )
            Spacer(Modifier.width(PAGE_END))
        }
    }
}

@Composable
private fun TreeRow(tree: HomeTree, isTicked: Boolean, onTick: () -> Unit) {
    val colors = OtTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (tree.canGo) Modifier.clickable(role = Role.Checkbox, onClick = onTick) else Modifier)
            .padding(vertical = OtSpace.s6, horizontal = OtSpace.s4),
        horizontalArrangement = Arrangement.spacedBy(OtSpace.s10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OtCheckbox(if (tree.canGo) isTicked else null)
        Column(Modifier.weight(1f)) {
            OtText(tree.branch, style = OtTheme.type.code.copy(color = colors.content01))
            OtText(tree.why, style = OtTheme.type.small.copy(color = colors.content05))
        }
        OtText(tree.where, style = OtTheme.type.small.copy(color = colors.content05), modifier = Modifier.width(WHERE_WIDTH))
        BasicText(
            sizeOf(tree.bytes),
            style = OtTheme.type.small.copy(color = colors.content05, fontFeatureSettings = OtType.TABULAR),
            modifier = Modifier.width(SIZE_WIDTH),
        )
    }
}

@Composable
private fun Quiet(text: String) {
    BasicText(text, style = OtTheme.type.body.copy(color = OtTheme.colors.content05), modifier = Modifier.padding(OtSpace.s4))
}

private val PAGE_WIDTH = 760.dp
private val PAGE_END = 88.dp
private val WHERE_WIDTH = 120.dp
private val SIZE_WIDTH = 56.dp
