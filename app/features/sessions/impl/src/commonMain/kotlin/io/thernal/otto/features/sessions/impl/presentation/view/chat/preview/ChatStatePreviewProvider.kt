package io.thernal.otto.features.sessions.impl.presentation.view.chat.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAgent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAsk
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAskKind
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatMessageItem
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPhase
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatQuestion
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatQuestionOption
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatRole
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatSubagent
import kotlinx.collections.immutable.persistentListOf

internal class ChatStatePreviewProvider : PreviewParameterProvider<ChatState> {
    override val values: Sequence<ChatState> = sequenceOf(
        ChatState(
            agent = ChatAgent(
                name = "Notification taps",
                state = SessionState.Working,
                repo = "Otto · app",
                path = "~/Desktop/Projects/Otto/app/ComposeMultiplatform",
                branch = "feat/notify-landing",
                isWorktree = true,
                model = "Opus 5.5",
                account = "personal",
                context = 34,
                parentId = null,
                parentName = null,
                childCount = 0,
                descendantCount = 0,
                lastLine = null,
                since = 0,
                sinceTime = "14:02",
                point = null,
            ),
            phase = ChatPhase.Working,
            isInTmux = true,
            messages = persistentListOf(
                ChatMessageItem(
                    id = "u1",
                    role = ChatRole.User,
                    text = "Run the core/protocol tests — the fixtures in docs changed. If they pass, commit and push.",
                    time = "11:42",
                ),
                ChatMessageItem(
                    id = "a1",
                    role = ChatRole.Assistant,
                    text = "Refreshing the fixtures from ../docs, then running the tests.",
                    time = "11:43",
                ),
                ChatMessageItem(
                    id = "a1:1",
                    role = ChatRole.Tool,
                    text = "Bash ./gradlew :core:protocol:allTests",
                    time = "11:43",
                ),
            ),
            before = "u0",
            isLoaded = true,
        ),
        ChatState(phase = ChatPhase.Idle, hasFailed = true),
        ChatState(
            agent = ChatAgent(
                name = "Release",
                state = SessionState.Asks,
                repo = "Otto · app",
                path = "~/Desktop/Projects/Otto/app/ComposeMultiplatform",
                branch = "feat/notify-landing",
                isWorktree = true,
                model = "Opus 5.5",
                account = "personal",
                context = 34,
                parentId = null,
                parentName = null,
                childCount = 0,
                descendantCount = 0,
                lastLine = null,
                since = 0,
                sinceTime = "14:02",
                point = null,
                subagents = persistentListOf(
                    ChatSubagent(id = "s1", name = "Tablet layout", state = SessionState.Asks, line = null),
                    ChatSubagent(id = "s2", name = "Deep link routes", state = SessionState.Working, line = null),
                ),
            ),
            phase = ChatPhase.Waiting,
            isInTmux = true,
            isLoaded = true,
            ask = ChatAsk(
                id = "-q",
                kind = ChatAskKind.Question,
                title = "Release",
                text = "Tag the release?",
                options = persistentListOf(),
                questions = persistentListOf(
                    ChatQuestion(
                        question = "Tag the release?",
                        header = "Release",
                        options = persistentListOf(
                            ChatQuestionOption(label = "Yes — tag v0.1.1 and push it", description = null),
                            ChatQuestionOption(label = "No, only the branch", description = null),
                        ),
                        isMultiSelect = false,
                    ),
                ),
            ),
        ),
    )
}
