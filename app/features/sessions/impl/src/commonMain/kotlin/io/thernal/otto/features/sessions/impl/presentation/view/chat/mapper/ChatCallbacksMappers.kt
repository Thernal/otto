package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.ChatAttachmentsIntent
import androidx.compose.runtime.Composable
import io.thernal.otto.features.sessions.impl.presentation.view.chat.agent.contract.AgentIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatBarCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatComposerCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatConfirmSheetCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatInfoSheetCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatPointChoicesCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatPointSayCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatSubagentsSheetCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.components.ChatThreadCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatConfirm

@Composable
internal fun ((ChatIntent) -> Unit).toChatBarCallbacks(
    onBack: () -> Unit,
    onNewAgent: () -> Unit,
): ChatBarCallbacks {
    return ChatBarCallbacks(
        onBack = onBack,
        onNewAgent = onNewAgent,
        onSubagents = { this(ChatIntent.Agent(AgentIntent.ShowSubagents)) },
        onClear = { this(ChatIntent.Agent(AgentIntent.Ask(ChatConfirm.Clear))) },
        onClose = { this(ChatIntent.Agent(AgentIntent.Ask(ChatConfirm.Close))) },
        onStop = { this(ChatIntent.Stop) },
    )
}

@Composable
internal fun ((ChatIntent) -> Unit).toChatThreadCallbacks(): ChatThreadCallbacks {
    return ChatThreadCallbacks(
        onLoadEarlier = { this(ChatIntent.LoadEarlier) },
        onReload = { this(ChatIntent.Reload) },
        onResend = { id -> this(ChatIntent.Resend(id)) },
        onEdit = { id -> this(ChatIntent.Edit(id)) },
        onRead = { id -> this(ChatIntent.Read(id)) },
        onStopReading = { this(ChatIntent.StopReading) },
    )
}

@Composable
internal fun ((ChatIntent) -> Unit).toChatPointSayCallbacks(): ChatPointSayCallbacks {
    return ChatPointSayCallbacks(
        onToggle = { point -> this(ChatIntent.Agent(AgentIntent.Toggle(point))) },
        onOption = { id -> this(ChatIntent.Option(id)) },
        onPick = { label -> this(ChatIntent.Pick(label)) },
        onNext = { this(ChatIntent.Next) },
        onClose = { this(ChatIntent.Agent(AgentIntent.Ask(ChatConfirm.Close))) },
    )
}

@Composable
internal fun ((ChatIntent) -> Unit).toChatPointChoicesCallbacks(): ChatPointChoicesCallbacks {
    return ChatPointChoicesCallbacks(
        onOption = { id -> this(ChatIntent.Option(id)) },
        onEscape = { this(ChatIntent.Escape) },
    )
}

@Composable
internal fun ((ChatIntent) -> Unit).toChatComposerCallbacks(): ChatComposerCallbacks {
    return ChatComposerCallbacks(
        onDraft = { text -> this(ChatIntent.Draft(text)) },
        onSend = { this(ChatIntent.Send) },
        onListen = { this(ChatIntent.Listen) },
        onStopListening = { this(ChatIntent.StopListening) },
        onRecord = { this(ChatIntent.Record) },
        onFinishRecording = { this(ChatIntent.FinishRecording) },
        onDropRecording = { this(ChatIntent.DropRecording) },
        onPhoto = { photo -> this(ChatIntent.Attachments(ChatAttachmentsIntent.AddPhoto(photo = photo))) },
        onFile = { file -> this(ChatIntent.Attachments(ChatAttachmentsIntent.AddFile(file = file))) },
        onRetryFile = { id -> this(ChatIntent.Attachments(ChatAttachmentsIntent.Retry(id = id))) },
        onRemoveFile = { id -> this(ChatIntent.Attachments(ChatAttachmentsIntent.Remove(id = id))) },
    )
}

@Composable
internal fun ((ChatIntent) -> Unit).toChatInfoSheetCallbacks(onParent: (String) -> Unit): ChatInfoSheetCallbacks {
    return ChatInfoSheetCallbacks(
        onParent = { parentId ->
            this(ChatIntent.Agent(AgentIntent.HideInfo))
            onParent(parentId)
        },
        onMove = { account -> this(ChatIntent.Agent(AgentIntent.Move(account))) },
        onDismiss = { this(ChatIntent.Agent(AgentIntent.HideInfo)) },
    )
}

/** A row opens that subagent's chat on top of this one: the sheet is not hidden, so Back returns to it open. */
@Composable
internal fun ((ChatIntent) -> Unit).toChatSubagentsSheetCallbacks(
    onSubagent: (String) -> Unit,
): ChatSubagentsSheetCallbacks {
    return ChatSubagentsSheetCallbacks(
        onOpen = onSubagent,
        onDismiss = { this(ChatIntent.Agent(AgentIntent.HideSubagents)) },
    )
}

@Composable
internal fun ((ChatIntent) -> Unit).toChatConfirmSheetCallbacks(): ChatConfirmSheetCallbacks {
    return ChatConfirmSheetCallbacks(
        onChildren = { isClosing -> this(ChatIntent.Agent(AgentIntent.ChooseChildren(isClosing))) },
        onConfirm = { this(ChatIntent.Agent(AgentIntent.Confirm)) },
        onDismiss = { this(ChatIntent.Agent(AgentIntent.Dismiss)) },
    )
}
