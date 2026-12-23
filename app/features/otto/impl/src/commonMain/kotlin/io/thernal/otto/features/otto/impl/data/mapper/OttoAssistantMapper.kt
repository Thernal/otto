package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.core.protocol.AssistantState
import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistant
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistantState
import io.thernal.otto.features.otto.impl.domain.model.OttoManager

internal fun AssistantDto.toOttoAssistant(): OttoAssistant {
    return OttoAssistant(
        macId = macId,
        mac = mac,
        state = state.toOttoAssistantState(),
        context = context,
        lastLine = lastLine,
        isTyping = isTyping,
        sessionId = sessionId,
        hasWindow = hasWindow,
    )
}

internal fun AssistantDto.toOttoManager(
    waiting: Int,
    isCurrent: Boolean,
): OttoManager {
    return OttoManager(
        macId = macId,
        computer = mac,
        state = state.toOttoAssistantState(),
        lastLine = lastLine,
        updatedAt = updatedAt,
        waiting = waiting,
        isCurrent = isCurrent,
    )
}

internal fun AssistantDto.toLocal(): OttoSharedLocal {
    return when (state) {
        AssistantState.Starting -> OttoSharedLocal.Starting
        AssistantState.Idle -> OttoSharedLocal.Idle
        AssistantState.Working -> OttoSharedLocal.Working
        AssistantState.Waiting -> OttoSharedLocal.Waiting
        AssistantState.Stopped -> OttoSharedLocal.Stopped
    }
}

private fun AssistantState.toOttoAssistantState(): OttoAssistantState {
    return when (this) {
        AssistantState.Starting -> OttoAssistantState.Starting
        AssistantState.Idle -> OttoAssistantState.Idle
        AssistantState.Working -> OttoAssistantState.Working
        AssistantState.Waiting -> OttoAssistantState.Waiting
        AssistantState.Stopped -> OttoAssistantState.Stopped
    }
}
