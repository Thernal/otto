package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.TaskState
import io.thernal.otto.features.otto.impl.data.model.NO_HUE
import io.thernal.otto.features.otto.impl.data.model.OttoTaskEntity
import kotlin.test.Test
import kotlin.test.assertEquals

class OttoTaskHuesTest {
    @Test
    fun `new tasks take the lowest places in the order they were made`() {
        val placed = listOf(task(id = "c", createdAt = 3), task(id = "a", createdAt = 1), task(id = "b", createdAt = 2))
            .placeHues()

        assertEquals(mapOf("a" to 0, "b" to 1, "c" to 2), placed.hues())
    }

    @Test
    fun `a task keeps its hue and a new one skips the places open tasks hold`() {
        val placed = listOf(
            task(id = "a", createdAt = 1, hue = 0),
            task(id = "b", createdAt = 2, hue = 2),
            task(id = "c", createdAt = 3),
            task(id = "d", createdAt = 4),
        ).placeHues()

        assertEquals(mapOf("a" to 0, "b" to 2, "c" to 1, "d" to 3), placed.hues())
    }

    @Test
    fun `a task that is over frees its place but keeps its hue`() {
        val placed = listOf(
            task(id = "a", createdAt = 1, hue = 0, state = TaskState.Done),
            task(id = "b", createdAt = 2, hue = 1, state = TaskState.Failed),
            task(id = "c", createdAt = 3),
        ).placeHues()

        assertEquals(mapOf("a" to 0, "b" to 1, "c" to 0), placed.hues())
    }

    @Test
    fun `a new task that is already over holds no place`() {
        val placed = listOf(
            task(id = "a", createdAt = 1, state = TaskState.Done),
            task(id = "b", createdAt = 2),
        ).placeHues()

        assertEquals(mapOf("a" to 0, "b" to 0), placed.hues())
    }

    private fun List<OttoTaskEntity>.hues(): Map<String, Int> {
        return associate { task -> task.id to task.hue }
    }

    private fun task(
        id: String,
        createdAt: Long,
        hue: Int = NO_HUE,
        state: TaskState = TaskState.Running,
    ): OttoTaskEntity {
        return OttoTaskEntity(
            id = id,
            title = id,
            project = null,
            state = state,
            summary = null,
            waitingOn = null,
            workers = "{}",
            workbench = null,
            profile = "personal",
            createdAt = createdAt,
            updatedAt = createdAt,
            hue = hue,
        )
    }
}
