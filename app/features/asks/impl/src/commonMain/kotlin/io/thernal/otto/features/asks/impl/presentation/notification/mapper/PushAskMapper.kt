package io.thernal.otto.features.asks.impl.presentation.notification.mapper

import io.thernal.otto.core.protocol.AskKind
import io.thernal.otto.core.protocol.AskOptionDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.PushDto
import io.thernal.otto.core.protocol.PushKind
import io.thernal.otto.features.asks.api.domain.model.Ask
import kotlinx.serialization.builtins.ListSerializer

/** Whether the computer cut the ask's body or its options off the push, to keep it within FCM's size. */
internal fun PushDto.isCut(): Boolean {
    val hasChoices = askKind == AskKind.Choice || askKind == AskKind.Question
    val isMissingChoices = hasChoices && options == null
    return kind == PushKind.Ask && (body == null || isMissingChoices)
}

/**
 * The push with what it lacks taken from [ask]: its text, a choice's options, or those of a question asked alone,
 * which a notification answers by their label.
 */
internal fun PushDto.completedBy(ask: Ask): PushDto {
    val choices = when (askKind) {
        AskKind.Choice -> ask.options.map { option -> AskOptionDto(id = option.id, label = option.label) }

        AskKind.Question ->
            ask.questions
                .singleOrNull()
                ?.options
                .orEmpty()
                .map { option -> AskOptionDto(id = option.label, label = option.label) }

        AskKind.Permission, AskKind.Text, null -> emptyList()
    }
    val encoded = choices.takeIf { found -> found.isNotEmpty() }?.let { found ->
        ProtocolJson.encodeToString(serializer = ListSerializer(AskOptionDto.serializer()), value = found)
    }
    val text = ask.text.takeIf { text -> text.isNotBlank() && text != body }
    return copy(body = body ?: ask.text, detail = detail ?: text?.takeIf { body != null }, options = options ?: encoded)
}

/**
 * The notification opened out: its status, then what the status is about — the agent's last words, the command asked.
 * Collapsed, it shows the status alone; a push from a computer before details is its body, as it was.
 */
internal fun PushDto.openedOut(): String? {
    val shown = listOfNotNull(body, detail).filter { line -> line.isNotBlank() }
    return shown.joinToString(separator = "\n").ifEmpty { null }
}
