package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.toCanonicalJson
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.otto.impl.data.source.OttoSignatureVerifier
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionTrust
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * How the card checks against [pin], the keys pinned for its Mac when the phone paired there — never against
 * `/macs`. A card with no signature is unsigned whether or not there is a pin: pairing again would not change it.
 */
internal fun OttoAction.toTrust(
    pin: MacPin?,
    verifier: OttoSignatureVerifier,
): OttoActionTrust {
    val signature = signature
    return when {
        kid == null || signature == null -> OttoActionTrust.Unsigned
        pin == null -> OttoActionTrust.NoPin
        kid != pin.kid -> OttoActionTrust.OtherKey
        verifier.isValid(key = pin.sign, text = toSignedText(), signature = signature) -> OttoActionTrust.Verified
        else -> OttoActionTrust.Forged
    }
}

/**
 * What the Mac signed when it made the card: the card without `state`, `result`, `updatedAt` and `signature`, as RFC
 * 8785 JSON — its `kid` included, the Mac's `digest`, and `taskId` and `inputs` left out when there are none, as the
 * Mac leaves them.
 */
internal fun OttoAction.toSignedText(): String {
    val fields = buildJsonObject {
        put(key = CREATED_AT, value = createdAt)
        put(key = DIGEST, value = digest)
        put(key = EXPIRES_AT, value = expiresAt)
        if (inputs.isNotEmpty()) {
            put(key = INPUTS, element = JsonArray(inputs.map { input -> input.toJson() }))
        }
        kid?.let { kid -> put(key = KID, value = kid) }
        put(key = KIND, value = COMMAND)
        put(key = MAC, value = mac)
        put(key = MAC_ID, value = macId)
        put(key = PURPOSE, value = purpose)
        put(key = RUN, element = run.toJson())
        taskId?.let { taskId -> put(key = TASK_ID, value = taskId) }
        put(key = TITLE, value = title)
    }
    return fields.toCanonicalJson()
}

private const val CREATED_AT = "createdAt"
private const val DIGEST = "digest"
private const val EXPIRES_AT = "expiresAt"
private const val INPUTS = "inputs"
private const val KID = "kid"
private const val KIND = "kind"
private const val COMMAND = "command"
private const val MAC = "mac"
private const val MAC_ID = "macId"
private const val PURPOSE = "purpose"
private const val RUN = "run"
private const val TASK_ID = "taskId"
private const val TITLE = "title"
