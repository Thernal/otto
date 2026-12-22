package io.thernal.otto.features.otto.impl.domain.model

/** A text up to this many characters; the Mac refuses a longer one. */
const val OTTO_ACTION_TEXT_LIMIT = 2_000

/** A card that is open and past its time is expired, whatever the Mac last wrote. */
fun OttoAction.stateAt(now: Long): OttoActionState {
    return if (state == OttoActionState.Open && now >= expiresAt) {
        OttoActionState.Expired
    } else {
        state
    }
}

/**
 * What stops the card from running at [now], or `null`: a card the phone cannot vouch for never runs, and the card's own
 * digest is checked, never the Mac's alone.
 */
fun OttoAction.blockAt(now: Long): OttoActionBlock? {
    return when {
        stateAt(now) == OttoActionState.Expired -> OttoActionBlock.Expired
        state != OttoActionState.Open -> OttoActionBlock.Closed
        trust != OttoActionTrust.Verified -> OttoActionBlock.Unverified
        digest != computedDigest -> OttoActionBlock.DigestMismatch
        else -> null
    }
}

/**
 * The ids of the inputs [given] does not answer as the Mac requires: a value for every input and none other — a text
 * filled and up to [OTTO_ACTION_TEXT_LIMIT] characters, a choice one of its options.
 */
fun OttoAction.invalidInputIds(given: Map<String, String>): Set<String> {
    val declared = inputs.map { input -> input.id }.toSet()
    val unknown = given.keys - declared
    val wrong = inputs.filterNot { input -> input.accepts(given[input.id]) }.map { input -> input.id }
    return unknown + wrong
}

private fun OttoActionInput.accepts(value: String?): Boolean {
    return when {
        value.isNullOrBlank() -> false
        kind == OttoActionInputKind.Choice -> value in options
        else -> value.length <= OTTO_ACTION_TEXT_LIMIT
    }
}
