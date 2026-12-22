package io.thernal.otto.desktop.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.composables.icons.lucide.ChevronsDownUp
import com.composables.icons.lucide.ChevronsUpDown
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.state.DsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.SquareTerminal
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.agentline.DsAgentLine
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.badge.DsBadgeTone
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.composer.DsComposer
import io.thernal.otto.core.designsystem.components.composer.DsComposerAttach
import io.thernal.otto.core.designsystem.components.computerline.DsComputerLine
import io.thernal.otto.core.designsystem.components.computerline.DsComputerLoad
import io.thernal.otto.core.designsystem.components.computertabs.DsComputerTab
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadWeight
import io.thernal.otto.core.designsystem.components.managerline.DsManagerLine
import io.thernal.otto.core.designsystem.components.needbar.DsNeedBar
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.components.repofolder.DsRepoFolder
import io.thernal.otto.core.designsystem.components.repofolder.DsRepoFolderCallbacks
import io.thernal.otto.core.designsystem.components.say.DsSay
import io.thernal.otto.core.designsystem.components.say.DsSayCallbacks
import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.DsStateSaid
import io.thernal.otto.core.designsystem.components.tabbar.DsTabBar
import io.thernal.otto.core.designsystem.components.tabbar.DsTabBarItem
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsThemeProvider
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import org.jetbrains.skia.EncodedImageFormat

/**
 * The phone's Agents tab, composed as `AgentsContent` and `HomeContent` compose it, from the round 13 board's data;
 * PNGs to `OTTO_PHONE_SHOTS` when it is set, skipped without it. A local check against the design, not a gate.
 */
class PhoneAgentsShotTest {
    private val folder = System.getenv("OTTO_PHONE_SHOTS")?.takeIf { it.isNotBlank() }?.let(::File)

    @Test
    fun `the Agents tab in light and dark`() {
        val out = folder ?: return
        out.mkdirs()
        shoot(out, "agents-light", isDark = false) { AgentsTab() }
        shoot(out, "agents-dark", isDark = true) { AgentsTab() }
        shoot(out, "agents-folded-light", isDark = false) { AgentsTab(isFolded = true) }
        shoot(out, "agents-folded-dark", isDark = true) { AgentsTab(isFolded = true) }
        shoot(out, "agents-renamed-light", isDark = false) { AgentsTab(macName = "Daemon") }
        shoot(out, "agents-rename-light", isDark = false) {
            AgentsTab()
            RenameDialog()
        }
        shoot(out, "chat-empty", isDark = false) { AgentChat(typed = "") }
        shoot(out, "managers", isDark = false) { Managers() }
        shoot(out, "greeting", isDark = false) { Greeting() }
        shoot(out, "chat-typed", isDark = false) {
            AgentChat(typed = "A tap on the notification should open the chat at the question, even when the app was closed.")
        }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun shoot(out: File, name: String, isDark: Boolean, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(
            width = WIDTH * SCALE,
            height = HEIGHT * SCALE,
            density = Density(SCALE.toFloat()),
            coroutineContext = Dispatchers.Unconfined,
        ) {
            DsThemeProvider(isDark = isDark) { content() }
        }
        try {
            var nanos = 0L
            repeat(FRAMES) {
                scene.render(nanos)
                nanos += FRAME_NANOS
                Thread.sleep(SETTLE_MS)
            }
            val png = scene.render(nanos).encodeToData(EncodedImageFormat.PNG)?.bytes
            assertTrue(png != null && png.isNotEmpty())
            File(out, "$name.png").writeBytes(png!!)
        } finally {
            scene.close()
        }
    }

    private companion object {
        const val WIDTH = 393
        const val HEIGHT = 852
        const val SCALE = 2
        const val FRAMES = 12
        const val FRAME_NANOS = 100_000_000L
        const val SETTLE_MS = 50L
    }
}

/**
 * As `AgentsContent` composes it: the head's key folds every folder while one is open; each folder says what its agents
 * do together, folded or open; [macName] is the name the phone gave "Otto · mac".
 */
@Composable
private fun AgentsTab(isFolded: Boolean = false, macName: String = "Otto · mac") {
    val isOpen = !isFolded
    DsPage {
        Column(modifier = Modifier.fillMaxSize()) {
            DsAppBar {
                DsText(text = "Agents", modifier = Modifier.weight(1f), style = DsTheme.typography.heading)
                DsIconButton(
                    icon = if (isOpen) Lucide.ChevronsDownUp else Lucide.ChevronsUpDown,
                    contentDescription = if (isOpen) "Collapse all folders" else "Expand all folders",
                    onClick = {},
                    emphasis = DsButtonEmphasis.quiet,
                    size = DsButtonSize.small,
                )
                DsIconButton(
                    icon = Lucide.Plus,
                    contentDescription = "New agent",
                    onClick = {},
                    emphasis = DsButtonEmphasis.quiet,
                    size = DsButtonSize.small,
                )
            }
            DsNeedBar(count = 4, text = "agents need you", openLabel = "Open", description = "Open the oldest", onOpen = {})
            DsComputerLine(
                tabs = persistentListOf(
                    DsComputerTab("Quiet Heron", 3, false, "Quiet Heron"),
                    DsComputerTab("Amber Otter", 1, false, "Amber Otter"),
                    DsComputerTab("Slate Lynx", 0, false, "Slate Lynx"),
                ),
                selected = 0,
                onSelect = {},
                offline = null,
                load = DsComputerLoad(
                    used = 3,
                    budget = 8,
                    segments = persistentListOf(
                        DsLoadSegment(2, DsLoadWeight.Normal),
                        DsLoadSegment(1, DsLoadWeight.Light),
                    ),
                    label = "Load",
                    description = "Load 3 of 8",
                ),
                onLoad = {},
            )
            LazyColumn(modifier = Modifier.weight(1f)) {
                // By the name shown, as the phone sorts them.
                val folders = listOf<Pair<String, @Composable () -> Unit>>(
                    "Otto · app" to {
                        Folder("Otto · app", 3, isOpen, tag = "Question", state = DsState.Needs)
                        if (isOpen) {
                            Row("Notification taps", DsAgentState.Working, "Working", "Running the app tests")
                            Row("Desk list keys", DsAgentState.Asks, "Asks you", "Which key opens an agent: ↩ or O?")
                            Row("Tablet layout", DsAgentState.Stopped, "Stopped", "12 min ago · two panes from 840 dp")
                        }
                    },
                    "Otto · docs" to {
                        Folder("Otto · docs", 2, isOpen, tag = null, state = DsState.Working)
                        if (isOpen) {
                            Row("Docs pass", DsAgentState.Working, "Working", "Reading the protocol notes")
                            Row("Spec read", DsAgentState.Stopped, "Stopped", "3 min ago · the folders spec")
                        }
                    },
                    macName to {
                        Folder(macName, 2, isOpen, tag = "2 waiting", state = DsState.Needs)
                        if (isOpen) {
                            Row("Session registry", DsAgentState.Permission, "Permission", "Run cargo test?")
                            Row("Daemon tests", DsAgentState.Failed, "Failed", "cargo test: 2 failed")
                        }
                    },
                    "Otto · design" to {
                        Folder("Otto · design", 2, isOpen, tag = null, state = DsState.Idle)
                        if (isOpen) {
                            Row("Icon sweep", DsAgentState.Stopped, "Stopped", "41 icons checked")
                            Row("Round 13 screens", DsAgentState.Stopped, "Stopped", "11:20 · 14 screens drawn")
                        }
                    },
                ).sortedBy { it.first.lowercase() }
                folders.forEach { (_, folder) ->
                    item {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) { folder() }
                    }
                }
            }
            DsTabBar {
                DsTabBarItem(
                    text = "Otto",
                    icon = Lucide.Sparkles,
                    isSelected = false,
                    onClick = {},
                    badgeCount = 2,
                    badgeTone = DsBadgeTone.Attention,
                )
                DsTabBarItem(
                    text = "Agents",
                    icon = Lucide.SquareTerminal,
                    isSelected = true,
                    onClick = {},
                    badgeCount = 4,
                    badgeTone = DsBadgeTone.Attention,
                )
                DsTabBarItem(text = "Archive", icon = Lucide.History, isSelected = false, onClick = {})
                DsTabBarItem(text = "Settings", icon = Lucide.Settings, isSelected = false, onClick = {})
            }
        }
    }
}

@Composable
private fun Row(name: String, state: DsAgentState, word: String, detail: String) {
    DsAgentLine(name = name, state = state, word = word, onPress = {}, detail = detail)
}

@Composable
private fun AgentChat(typed: String) {
    DsPage {
        Column(modifier = Modifier.fillMaxSize()) {
            DsAppBar(
                navigation = {
                    DsIconButton(
                        icon = Lucide.ArrowLeft,
                        contentDescription = "Back",
                        onClick = {},
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                    )
                },
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    DsText(text = "Notification taps", style = DsTheme.typography.heading)
                    androidx.compose.foundation.layout.Row(
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
                            DsTheme.space.space4,
                        ),
                    ) {
                        DsStateSaid(state = DsAgentState.Working, word = "Working", style = DsTheme.typography.caption)
                        DsText(text = "· Opus", style = DsTheme.typography.caption, color = DsTheme.colors.content02)
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            DsComposer(
                text = androidx.compose.runtime.rememberUpdatedState(typed),
                onChange = {},
                onSend = {},
                placeholder = "Message Notification taps",
                description = "Message Notification taps",
                sendIcon = Lucide.ArrowUp,
                sendDescription = "Send",
                modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 12.dp),
                attach = {
                    DsComposerAttach(isOpen = false, onToggle = {}, description = "Attach", closeDescription = "Close")
                },
                idle = {
                    DsIconButton(
                        icon = Lucide.Mic,
                        contentDescription = "Voice",
                        onClick = {},
                        emphasis = DsButtonEmphasis.secondary,
                        size = DsButtonSize.small,
                    )
                },
            )
        }
    }
}

@Composable
private fun Greeting() {
    DsPage {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.Bottom,
        ) {
            DsSay(
                title = "Tell me what to do, and where",
                isOpen = true,
                callbacks = DsSayCallbacks(onToggle = {}),
                keys = {
                    listOf("Otto · app", "Otto · mac", "Atlas").forEach { label ->
                        DsButton(onClick = {}, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
                            DsText(text = label)
                        }
                    }
                },
                description = {
                    DsText(
                        text = "“Open an agent in Otto mac” is enough: I find the repo in your project hubs and pass on " +
                            "what you write.",
                    )
                },
            )
            Spacer(modifier = Modifier.height(150.dp))
        }
    }
}

@Composable
private fun Managers() {
    DsPage {
        Column(modifier = Modifier.fillMaxSize().padding(top = 500.dp)) {
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.padding(start = 16.dp, end = 4.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                DsText(text = "Managers", modifier = Modifier.weight(1f), style = DsTheme.typography.heading)
                DsIconButton(
                    icon = Lucide.X,
                    contentDescription = "Close",
                    onClick = {},
                    emphasis = DsButtonEmphasis.quiet,
                    size = DsButtonSize.small,
                )
            }
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                DsManagerLine(
                    name = "Otto",
                    detail = "Quiet Heron · Which Atlas agent should take the login test?",
                    isReachable = true,
                    onPress = {},
                    waiting = 1,
                    isCurrent = true,
                )
                DsManagerLine(
                    name = "Otto",
                    detail = "Amber Otter · Asks: send build 88 to test?",
                    isReachable = true,
                    onPress = {},
                    waiting = 1,
                )
                DsManagerLine(
                    name = "Otto",
                    detail = "Slate Lynx · Figma fidelity: phase 2 pushed",
                    isReachable = true,
                    onPress = {},
                )
                DsManagerLine(name = "Otto", detail = "Copper Finch · Offline since 11:20", isReachable = false, onPress = {})
            }
        }
    }
}

/** The rename dialog as overlay-kit's dialog draws it on the phone (overlay-kit has no desktop target to render it). */
@Composable
private fun RenameDialog() {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .background(DsTheme.colors.background02, DsTheme.rounding.radiusLg)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
        ) {
            DsText(text = "Rename folder", style = DsTheme.typography.title)
            DsTextField(
                text = rememberUpdatedState("Daemon"),
                onChange = {},
                label = "Name",
                hint = "Empty gives back “Otto · mac”",
            )
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8, Alignment.End),
            ) {
                DsButton(onClick = {}, emphasis = DsButtonEmphasis.quiet) { DsText(text = "Cancel") }
                DsButton(onClick = {}) { DsText(text = "Save") }
            }
        }
    }
}

@Composable
private fun Folder(name: String, count: Int, isOpen: Boolean, tag: String?, state: DsState? = null) {
    DsRepoFolder(
        name = name,
        path = null,
        count = count,
        isOpen = isOpen,
        toggleLabel = "Fold $name",
        countDescription = "$count agents",
        callbacks = DsRepoFolderCallbacks(onToggle = {}),
        tag = tag,
        tagState = DsState.Needs.takeIf { tag != null },
        state = state,
    )
}
