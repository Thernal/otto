package io.thernal.otto.features.otto.impl.data.repository

import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.thernal.otto.features.otto.impl.OttoFixtures
import io.thernal.otto.features.otto.impl.domain.model.OttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoProfile
import io.thernal.otto.features.otto.impl.domain.model.OttoRole
import io.thernal.otto.features.otto.impl.domain.model.OttoSay
import io.thernal.otto.features.otto.impl.domain.model.OttoSayCommand
import io.thernal.otto.features.otto.impl.domain.model.OttoSayKey
import io.thernal.otto.features.otto.impl.domain.repository.OttoRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class OttoSharedRepositoryImplTest {
    private val ottoRepository = mock<OttoRepository>()
    private val ottoSharedRepository = OttoSharedRepositoryImpl(ottoRepository = ottoRepository)

    private fun message(
        role: OttoRole,
        keys: List<OttoSayKey>,
    ): OttoMessage {
        return OttoFixtures.message(id = "m1", taskId = null, createdAt = 1, role = role).copy(
            say = OttoSay(
                title = "Which agent?",
                body = null,
                glyph = null,
                icon = null,
                isOpen = true,
                link = null,
                keys = keys,
            ),
        )
    }

    private suspend fun questions(message: OttoMessage): Int {
        every { ottoRepository.newestMainMessages() } returns flowOf(mapOf(OttoProfile.Personal to message))
        every { ottoRepository.waiting() } returns flowOf(emptyMap())
        return ottoSharedRepository.openQuestions().first()
    }

    @Test
    fun `Otto's newest message with keys is a question`() = runTest {
        val command = OttoSayCommand(name = "agent.answer", macId = OttoFixtures.OTTO_MAC, args = emptyMap())
        val key = OttoSayKey(label = "Yes", command = command, isPick = true)

        assertEquals(1, questions(message(role = OttoRole.Assistant, keys = listOf(key))))
        assertEquals(0, questions(message(role = OttoRole.Assistant, keys = emptyList())))
        assertEquals(0, questions(message(role = OttoRole.Owner, keys = listOf(key))))
    }

    @Test
    fun `with managers heard the count is every manager's chats that wait`() = runTest {
        every { ottoRepository.newestMainMessages() } returns flowOf(emptyMap())
        every { ottoRepository.waiting() } returns flowOf(mapOf("heron" to 1, "otter" to 2, "lynx" to 0))

        assertEquals(3, ottoSharedRepository.openQuestions().first())
    }
}
