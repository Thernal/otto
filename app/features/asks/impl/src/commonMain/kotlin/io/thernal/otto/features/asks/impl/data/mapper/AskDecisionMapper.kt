package io.thernal.otto.features.asks.impl.data.mapper

import io.thernal.otto.features.asks.api.domain.model.AskDecision

/** A permission ask's options, as the Mac offers them. */
internal fun AskDecision.toOptionId(): String {
    return when (this) {
        AskDecision.Allow -> "allow"
        AskDecision.Deny -> "deny"
    }
}
