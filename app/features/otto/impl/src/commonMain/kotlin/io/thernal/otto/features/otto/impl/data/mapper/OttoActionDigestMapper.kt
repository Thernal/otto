package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.toCanonicalJson
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionArg
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInput
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInputKind
import io.thernal.otto.features.otto.impl.domain.model.OttoActionRun
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okio.ByteString.Companion.encodeUtf8

/**
 * What the phone signs into `runAction`: the SHA-256 of `{ kind, macId, run, inputs }` as RFC 8785 JSON, lowercase
 * hex, taken from the card as it is kept and shown — `args` and `inputs` left out when empty, as the Mac leaves them.
 */
internal fun OttoAction.toDigest(): String {
    val fields = buildJsonObject {
        put(key = KIND, value = COMMAND)
        put(key = MAC_ID, value = macId)
        put(key = RUN, element = run.toJson())
        if (inputs.isNotEmpty()) {
            put(key = INPUTS, element = JsonArray(inputs.map { input -> input.toJson() }))
        }
    }
    return fields.toCanonicalJson().encodeUtf8().sha256().hex()
}

internal fun OttoActionRun.toJson(): JsonObject {
    return buildJsonObject {
        put(key = PROGRAM, value = program)
        if (args.isNotEmpty()) {
            put(
                key = ARGS,
                element = JsonArray(
                    args.map { arg ->
                        when (arg) {
                            is OttoActionArg.Value -> buildJsonObject { put(key = VALUE, value = arg.value) }
                            is OttoActionArg.Input -> buildJsonObject { put(key = INPUT, value = arg.id) }
                        }
                    },
                ),
            )
        }
        put(key = CWD, value = cwd)
        script?.let { script ->
            val fields = buildJsonObject {
                put(key = SHA256, value = script.sha256)
                put(key = TEXT, value = script.text)
            }
            put(key = SCRIPT, element = fields)
        }
    }
}

internal fun OttoActionInput.toJson(): JsonObject {
    return buildJsonObject {
        put(key = ID, value = id)
        put(key = LABEL, value = label)
        put(
            key = KIND,
            value = when (kind) {
                OttoActionInputKind.Text -> "text"
                OttoActionInputKind.Choice -> "choice"
            },
        )
        placeholder?.let { placeholder -> put(key = PLACEHOLDER, value = placeholder) }
        if (options.isNotEmpty()) {
            put(key = OPTIONS, element = buildJsonArray { options.forEach { option -> add(JsonPrimitive(option)) } })
        }
    }
}

private const val KIND = "kind"
private const val COMMAND = "command"
private const val MAC_ID = "macId"
private const val RUN = "run"
private const val INPUTS = "inputs"
private const val PROGRAM = "program"
private const val ARGS = "args"
private const val VALUE = "value"
private const val INPUT = "input"
private const val CWD = "cwd"
private const val SCRIPT = "script"
private const val SHA256 = "sha256"
private const val TEXT = "text"
private const val ID = "id"
private const val LABEL = "label"
private const val PLACEHOLDER = "placeholder"
private const val OPTIONS = "options"
