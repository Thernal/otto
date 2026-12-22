package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The point each kind lands on: its title, what is under it, and where its answers are. */
class DeskPointTest {
    @Test
    fun `an ask lands on its question with the choices above the input`() {
        val point = deskPointOf(DeskPointFixtures.ask)!!
        assertEquals(DeskPointKind.Ask, point.kind)
        assertEquals("Where should a question tap land?", point.title)
        assertEquals(listOf("At the end of the chat", "At the question card"), point.choices.map { it.label })
        assertEquals(emptyList(), point.keys)
    }

    @Test
    fun `a permission lands on its command`() {
        val point = deskPointOf(DeskPointFixtures.permission)!!
        assertEquals(DeskPointKind.Permission, point.kind)
        assertEquals("Run cargo test -p otto-daemon sessions?", point.title)
        assertEquals("cargo test -p otto-daemon sessions", point.code)
        assertEquals(listOf("Yes", "No"), point.choices.map { it.label })
    }

    @Test
    fun `a stuck screen lands on what the screen shows`() {
        val point = deskPointOf(DeskPointFixtures.screen)!!
        assertEquals(DeskPointKind.Screen, point.kind)
        assertEquals("Stuck at a menu · 2m", point.title)
        assertEquals(DeskPointFixtures.screen.point?.excerpt, point.code)
        assertEquals(2, point.choices.size)
    }

    @Test
    fun `a failure lands on its error with its two ways on as keys`() {
        val point = deskPointOf(DeskPointFixtures.failure)!!
        assertEquals(DeskPointKind.Failure, point.kind)
        assertEquals("Ended · 2m", point.title)
        assertEquals("API Error: 529 overloaded_error", point.code)
        assertEquals(listOf("Start again", "Close"), point.keys)
        assertEquals(emptyList(), point.choices)
    }

    @Test
    fun `a done agent lands on its result, which offers to close it`() {
        val point = deskPointOf(DeskPointFixtures.result)!!
        assertEquals(DeskPointKind.Result, point.kind)
        assertEquals("12 strings in en, az, ru", point.text)
        assertEquals(listOf("Close"), point.keys)
    }

    @Test
    fun `several questions are the point one after another`() {
        val first = deskPointOf(DeskPointFixtures.questions)!!
        val second = deskPointOf(DeskPointFixtures.questions, answered = 1)!!
        assertEquals("Which branch?", first.title)
        assertEquals("Question 1 of 2", first.text)
        assertEquals(listOf("main", "dev"), first.choices.map { it.label })
        assertEquals("Which model?", second.title)
        assertEquals(listOf("Opus"), second.choices.map { it.label })
    }

    @Test
    fun `an agent at work has no point`() {
        assertNull(deskPointOf(DeskPointFixtures.base.copy(state = DsState.Working)))
    }
}
