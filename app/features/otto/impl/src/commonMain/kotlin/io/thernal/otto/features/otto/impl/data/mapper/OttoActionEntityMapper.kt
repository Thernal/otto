package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.ActionArgDto
import io.thernal.otto.core.protocol.ActionDto
import io.thernal.otto.core.protocol.ActionInputDto
import io.thernal.otto.core.protocol.ActionInputKind
import io.thernal.otto.core.protocol.ActionResultDto
import io.thernal.otto.core.protocol.ActionRunDto
import io.thernal.otto.core.protocol.ActionScriptDto
import io.thernal.otto.core.protocol.ActionState
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.otto.impl.data.model.OttoActionEntity
import io.thernal.otto.features.otto.impl.data.source.OttoSignatureVerifier
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionArg
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInput
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInputKind
import io.thernal.otto.features.otto.impl.domain.model.OttoActionResult
import io.thernal.otto.features.otto.impl.domain.model.OttoActionRun
import io.thernal.otto.features.otto.impl.domain.model.OttoActionScript
import io.thernal.otto.features.otto.impl.domain.model.OttoActionState
import io.thernal.otto.features.otto.impl.domain.model.OttoActionTrust
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer

internal fun ActionDto.toOttoActionEntity(id: String): OttoActionEntity {
    return OttoActionEntity(
        id = id,
        macId = macId,
        mac = mac,
        taskId = taskId,
        title = title,
        purpose = purpose,
        run = ProtocolJson.encodeToString(serializer = ActionRunDto.serializer(), value = run),
        inputs = inputs?.let { list -> ProtocolJson.encodeToString(serializer = Inputs, value = list) },
        digest = digest,
        state = state,
        result = result?.let { dto ->
            ProtocolJson.encodeToString(
                serializer = ActionResultDto.serializer(),
                value = dto,
            )
        },
        createdAt = createdAt,
        expiresAt = expiresAt,
        updatedAt = updatedAt,
        kid = kid,
        signature = signature,
    )
}

/**
 * `null` for a card whose kept JSON this version cannot read — it shows as its message's text. Its trust is checked
 * against [pin], the keys pinned for its Mac.
 */
internal fun OttoActionEntity.toOttoAction(
    pin: MacPin?,
    verifier: OttoSignatureVerifier,
): OttoAction? {
    val card = try {
        OttoAction(
            id = id,
            macId = macId,
            mac = mac,
            taskId = taskId,
            title = title,
            purpose = purpose,
            run = ProtocolJson.decodeFromString(
                deserializer = ActionRunDto.serializer(),
                string = run,
            ).toOttoActionRun(),
            inputs = inputs?.let { json -> ProtocolJson.decodeFromString(deserializer = Inputs, string = json) }
                .orEmpty()
                .map { input -> input.toOttoActionInput() },
            digest = digest,
            computedDigest = "",
            state = state.toOttoActionState(),
            result = result?.let { json ->
                ProtocolJson.decodeFromString(deserializer = ActionResultDto.serializer(), string = json)
            }?.toOttoActionResult(),
            createdAt = createdAt,
            expiresAt = expiresAt,
            updatedAt = updatedAt,
            kid = kid,
            signature = signature,
            trust = OttoActionTrust.Unsigned,
        )
    } catch (
        @Suppress("SwallowedException") unreadable: SerializationException,
    ) {
        return null
    }
    return card.copy(computedDigest = card.toDigest(), trust = card.toTrust(pin = pin, verifier = verifier))
}

private fun ActionRunDto.toOttoActionRun(): OttoActionRun {
    return OttoActionRun(
        program = program,
        args = args.orEmpty().map { arg -> arg.toOttoActionArg() },
        cwd = cwd,
        script = script?.toOttoActionScript(),
    )
}

private fun ActionArgDto.toOttoActionArg(): OttoActionArg {
    return input?.let { id -> OttoActionArg.Input(id = id) } ?: OttoActionArg.Value(value = value.orEmpty())
}

private fun ActionScriptDto.toOttoActionScript(): OttoActionScript {
    return OttoActionScript(sha256 = sha256, text = text)
}

private fun ActionInputDto.toOttoActionInput(): OttoActionInput {
    return OttoActionInput(
        id = id,
        label = label,
        kind = when (kind) {
            ActionInputKind.Text -> OttoActionInputKind.Text
            ActionInputKind.Choice -> OttoActionInputKind.Choice
        },
        placeholder = placeholder,
        options = options.orEmpty(),
    )
}

private fun ActionResultDto.toOttoActionResult(): OttoActionResult {
    return OttoActionResult(exitCode = exitCode, output = output, error = error, at = at)
}

private fun ActionState.toOttoActionState(): OttoActionState {
    return when (this) {
        ActionState.Open -> OttoActionState.Open
        ActionState.Running -> OttoActionState.Running
        ActionState.Done -> OttoActionState.Done
        ActionState.Failed -> OttoActionState.Failed
        ActionState.Declined -> OttoActionState.Declined
        ActionState.Expired -> OttoActionState.Expired
    }
}

private val Inputs = ListSerializer(ActionInputDto.serializer())
