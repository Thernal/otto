package io.thernal.otto.features.sessions.impl.presentation.view.group.contract

import io.thernal.otto.core.presentation.api.string.UiString

sealed interface GroupEffect {
    data class Failed(
        val reason: UiString,
    ) : GroupEffect
}
