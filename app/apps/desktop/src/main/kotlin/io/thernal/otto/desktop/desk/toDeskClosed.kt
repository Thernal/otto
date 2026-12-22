package io.thernal.otto.desktop.desk

import io.thernal.otto.core.protocol.ArchiveDto
import io.thernal.otto.core.protocol.ArchiveHitDto
import io.thernal.otto.core.protocol.LiveState

internal fun ArchiveDto.toDeskClosed(macId: String, sessionId: String): DeskClosed = DeskClosed(
    macId = macId,
    sessionId = sessionId,
    name = name,
    repo = repo?.name,
    path = repo?.path,
    branch = branch,
    model = model,
    closedAt = closed,
    took = took,
    state = state?.word(),
    result = result,
    checked = checked,
)

internal fun ArchiveHitDto.toDeskClosed(macId: String): DeskClosed = DeskClosed(
    macId = macId,
    sessionId = sessionId,
    name = name,
    repo = repo?.name,
    path = repo?.path,
    branch = branch,
    model = model,
    closedAt = closed,
    took = took,
    state = state?.word(),
    result = result,
    checked = checked,
    hit = hit,
)

private fun LiveState.word(): String = name.lowercase()
