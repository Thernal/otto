package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract.OttoActionIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoComposerCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoManagersSheetCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoChatBarCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoMenuCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoSearchBarCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.components.OttoThreadCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesIntent

internal fun ((OttoIntent) -> Unit).toOttoChatBarCallbacks(callbacks: OttoCallbacks): OttoChatBarCallbacks {
    return OttoChatBarCallbacks(
        onBack = callbacks.onBack,
        onRenew = { this(OttoIntent.Renew) },
        menu = OttoMenuCallbacks(
            onSearch = { this(OttoIntent.OpenSearch) },
            onStop = { this(OttoIntent.Interrupt) },
        ),
        onChoose = { this(OttoIntent.OpenManagers) },
    )
}

internal fun ((OttoIntent) -> Unit).toOttoManagersSheetCallbacks(): OttoManagersSheetCallbacks {
    return OttoManagersSheetCallbacks(
        onChoose = { macId -> this(OttoIntent.ChooseManager(macId = macId)) },
        onClose = { this(OttoIntent.CloseManagers) },
    )
}

internal fun ((OttoIntent) -> Unit).toOttoThreadCallbacks(): OttoThreadCallbacks {
    return OttoThreadCallbacks(
        onNearTop = { this(OttoIntent.NearTop) },
        onResend = { id -> this(OttoIntent.Resend(id = id)) },
        onFocused = { this(OttoIntent.Focused) },
        onAction = { id -> this(OttoIntent.Action(OttoActionIntent.Open(id = id))) },
        onReply = { id, text -> this(OttoIntent.Reply(key = id, text = text)) },
        onFile = { file -> this(OttoIntent.File(OttoFilesIntent.Open(file = file))) },
        onStartReply = { id, selected -> this(OttoIntent.StartReply(messageId = id, selected = selected)) },
        onOpenQuote = { id -> this(OttoIntent.OpenQuote(messageId = id)) },
        onSayKey = { id, key -> this(OttoIntent.SayKey(messageId = id, key = key)) },
        onSayLink = { route -> this(OttoIntent.SayLink(route = route)) },
    )
}

internal fun ((OttoIntent) -> Unit).toOttoSearchBarCallbacks(): OttoSearchBarCallbacks {
    return OttoSearchBarCallbacks(
        onQuery = { text -> this(OttoIntent.Query(text = text)) },
        onClose = { this(OttoIntent.CloseSearch) },
    )
}

internal fun ((OttoIntent) -> Unit).toOttoSearchResultCallback(): (String) -> Unit {
    return { id -> this(OttoIntent.OpenResult(id = id)) }
}

internal fun ((OttoIntent) -> Unit).toOttoComposerCallbacks(): OttoComposerCallbacks {
    return OttoComposerCallbacks(
        onDraft = { text -> this(OttoIntent.Draft(text = text)) },
        onSend = { this(OttoIntent.Send) },
        onCancelReply = { this(OttoIntent.CancelReply) },
        onPhoto = { photo -> this(OttoIntent.AddPhoto(photo = photo)) },
        onRemovePhoto = { index -> this(OttoIntent.RemovePhoto(index = index)) },
        onFile = { file -> this(OttoIntent.AddFile(file = file)) },
        onRetryFile = { id -> this(OttoIntent.RetryFile(id = id)) },
        onRemoveFile = { id -> this(OttoIntent.RemoveFile(id = id)) },
        onListen = { this(OttoIntent.Listen) },
        onStopListening = { this(OttoIntent.StopListening) },
    )
}
