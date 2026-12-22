package io.thernal.otto.features.sessions.impl.presentation.view.load.model

/** Both windows `null` until a statusline of the account reported them; [today] with the week. */
data class LoadAccount(
    val id: String,
    val alias: String,
    val fiveHour: LoadWindow?,
    val week: LoadWindow?,
    val today: LoadToday?,
)
