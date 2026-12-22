package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

class ChatMessageMapperTest {
    @Test
    fun `a message's time is the clock face`() {
        val at = LocalDateTime(year = 2026, month = 11, day = 20, hour = 9, minute = 5).toInstant(TimeZone.UTC)

        assertEquals("09:05", at.toEpochMilliseconds().toChatTime(timeZone = TimeZone.UTC))
    }

    @Test
    fun `every state is a glyph and a session that has ended is a stopped one`() {
        val glyphs = listOf(
            SessionState.Working,
            SessionState.Asks,
            SessionState.Permission,
            SessionState.Stuck,
            SessionState.Idle,
            SessionState.Done,
            SessionState.Failed,
            null,
        ).map { state -> state.toDsState(isEnded = false) }

        assertEquals(
            listOf(
                DsState.Working,
                DsState.Needs,
                DsState.Needs,
                DsState.Needs,
                DsState.Idle,
                DsState.Done,
                DsState.Failed,
                DsState.Stopped,
            ),
            glyphs,
        )
        assertEquals(DsState.Stopped, SessionState.Working.toDsState(isEnded = true))
    }
}
