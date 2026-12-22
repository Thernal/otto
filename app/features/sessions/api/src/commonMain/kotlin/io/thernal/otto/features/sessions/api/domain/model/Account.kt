package io.thernal.otto.features.sessions.api.domain.model

/** A Claude account some Mac has; [place] (1-based) is its order by alias, which picks its colour. */
data class Account(
    val id: String,
    val alias: String,
    val place: Int,
)
