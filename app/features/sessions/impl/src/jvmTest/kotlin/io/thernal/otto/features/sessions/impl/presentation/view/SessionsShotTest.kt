package io.thernal.otto.features.sessions.impl.presentation.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalFrame
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalTyped
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.testing.PhoneShots
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto
import io.thernal.otto.features.otto.api.presentation.picker.LocalOttoPickers
import io.thernal.otto.features.otto.api.presentation.picker.OttoPickers
import io.thernal.otto.features.sessions.impl.presentation.view.archive.ArchiveContent
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.archive.preview.ArchiveStatePreviewProvider
import io.thernal.otto.features.sessions.impl.presentation.view.chat.ChatContent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.preview.ChatStatePreviewProvider
import io.thernal.otto.features.sessions.impl.presentation.view.group.GroupContent
import io.thernal.otto.features.sessions.impl.presentation.view.group.attach.contract.GroupAttachState
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupAttachRow
import io.thernal.otto.features.sessions.impl.presentation.view.group.components.GroupTerminal
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupState
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupReply
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupTab
import io.thernal.otto.features.sessions.impl.presentation.view.load.LoadContent
import io.thernal.otto.features.sessions.impl.presentation.view.load.contract.LoadCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.load.preview.LoadStatePreviewProvider
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.NewAgentContent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.preview.NewAgentStatePreviewProvider
import kotlin.test.Test
import kotlinx.collections.immutable.persistentListOf

/** The agents' screens as a phone draws them, for a look beside the design; see [PhoneShots]. */
class SessionsShotTest {
    private val shots = PhoneShots()

    @Test
    fun `a group and its agents`() {
        val callbacks = GroupCallbacks(onBack = {}, onChat = {}, onNewAgent = {})
        shots.shoot("group") {
            GroupContent(state = rememberUpdatedState(GroupSample), onIntent = {}, callbacks = callbacks)
        }
        shots.shoot("group-earlier") {
            GroupContent(
                state = rememberUpdatedState(GroupSample.copy(isStale = true)),
                onIntent = {},
                callbacks = callbacks,
            )
        }
        shots.shoot("group-typing", keyboard = 300) {
            GroupContent(
                state = rememberUpdatedState(
                    GroupSample.copy(
                        typed = OtTerminalTyped(text = " yes"),
                        isCtrl = true,
                        answers = persistentListOf(),
                    ),
                ),
                onIntent = {},
                callbacks = callbacks,
            )
        }
        // "❯ run the tests" with its last word taken back and another one begun.
        shots.shoot("group-taking-back", keyboard = 300) {
            GroupContent(
                state = rememberUpdatedState(
                    GroupSample.copy(
                        frame = OtTerminalFrame(
                            text = "⏺ Done.\n\n❯ run the tests",
                            cols = 57,
                            rows = 43,
                            cursor = OtTerminalFrame.Cursor(x = 15, y = 2),
                        ),
                        typed = OtTerminalTyped(text = "b", back = 5),
                        answers = persistentListOf(),
                    ),
                ),
                onIntent = {},
                callbacks = callbacks,
            )
        }
    }

    @Test
    fun `a file on its way into a terminal`() {
        shots.shoot("group-attach") {
            CompositionLocalProvider(LocalOttoPickers provides SamplePickers) {
                Column(modifier = Modifier.fillMaxSize().background(OtTheme.colors.background01)) {
                    GroupTerminal(
                        group = GroupSample.copy(
                            answers = persistentListOf(),
                            attach = GroupAttachState(name = "build.log", percent = 40),
                        ),
                        onIntent = {},
                        modifier = Modifier.weight(1f),
                    )
                    GroupAttachRow(onPhoto = {}, onFile = {})
                }
            }
        }
    }

    @Test
    fun `Otto's window under its tab's head`() {
        shots.shoot("otto-window") {
            Column(modifier = Modifier.fillMaxSize().background(OtTheme.colors.background01)) {
                OtAppBar(title = "Otto")
                GroupTerminal(
                    group = GroupSample.copy(tabs = persistentListOf(), answers = persistentListOf()),
                    onIntent = {},
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    @Test
    fun `an agent's chat`() {
        ChatStatePreviewProvider().values.take(SAMPLES).forEachIndexed { index, state ->
            shots.shoot("chat-$index") {
                ChatContent(
                    state = rememberUpdatedState(state),
                    onIntent = {},
                    callbacks = ChatCallbacks(onBack = {}, onParent = {}, onNewAgent = {}),
                )
            }
        }
    }

    @Test
    fun `a new agent, the archive and the load`() {
        NewAgentStatePreviewProvider().values.toList().forEachIndexed { index, state ->
            shots.shoot("newagent-$index") {
                NewAgentContent(
                    state = rememberUpdatedState(state),
                    onIntent = {},
                    callbacks = NewAgentCallbacks(onBack = {}),
                )
            }
        }
        listOf(NewAgentOption.Permission, NewAgentOption.Branch, NewAgentOption.Repo).forEach { option ->
            val keyboard = if (option == NewAgentOption.Branch) {
                330
            } else {
                0
            }
            shots.shoot("newagent-pick-${option.name.lowercase()}", keyboard = keyboard) {
                NewAgentContent(
                    state = rememberUpdatedState(NewAgentStatePreviewProvider().values.first().copy(picker = option)),
                    onIntent = {},
                    callbacks = NewAgentCallbacks(onBack = {}),
                )
            }
        }
        shots.shoot("archive") {
            ArchiveContent(
                state = rememberUpdatedState(ArchiveStatePreviewProvider().values.first()),
                onIntent = {},
                callbacks = ArchiveCallbacks(onOpen = {}),
            )
        }
        shots.shoot("load") {
            LoadContent(
                state = rememberUpdatedState(LoadStatePreviewProvider().values.first()),
                callbacks = LoadCallbacks(onBack = {}),
            )
        }
    }
}

private const val SAMPLES = 3

private val GroupSample = GroupState(
    title = "Otto mac",
    tabs = persistentListOf(
        GroupTab("1", "Arxivdə axtarış", OtStateKind.Perm),
        GroupTab("2", "WSL spike", OtStateKind.Work),
        GroupTab("3", "cargo watch", OtStateKind.Idle),
    ),
    selected = "1",
    frame = OtTerminalFrame(
        text = TerminalSample,
        cols = 57,
        rows = 43,
        cursor = OtTerminalFrame.Cursor(x = 2, y = 29),
    ),
    askId = "1",
    answers = persistentListOf(GroupReply.Permit(isAllowed = false), GroupReply.Permit(isAllowed = true)),
)

private object SamplePickers : OttoPickers {
    @Composable
    override fun rememberPhotoPicker(onPicked: (OttoSharedPhoto) -> Unit): () -> Unit = {}

    @Composable
    override fun rememberFilePicker(onPicked: (OttoSharedFile) -> Unit): () -> Unit = {}
}
