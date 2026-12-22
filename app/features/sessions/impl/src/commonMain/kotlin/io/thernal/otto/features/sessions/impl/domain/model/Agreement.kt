package io.thernal.otto.features.sessions.impl.domain.model

/**
 * What the managers agreed on [topic] (`phoneTests`, `heavyBuilds`): it runs [on] a computer's id, or `own` — heavy
 * builds on each repo's own computer.
 */
data class Agreement(
    val topic: String,
    val on: String,
)
