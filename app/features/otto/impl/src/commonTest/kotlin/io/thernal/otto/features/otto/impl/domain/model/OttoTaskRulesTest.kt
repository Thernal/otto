package io.thernal.otto.features.otto.impl.domain.model

import io.thernal.otto.features.otto.impl.OttoFixtures.task
import kotlin.test.Test
import kotlin.test.assertEquals

class OttoTaskRulesTest {
    @Test
    fun `a task that waits and has unread messages counts once`() {
        val tasks = listOf(
            task(id = "waits", state = OttoTaskState.Waiting),
            task(id = "both", state = OttoTaskState.Waiting),
            task(id = "reads"),
            task(id = "quiet"),
            task(id = "done", state = OttoTaskState.Done),
        )

        val count = tasks.countNeedingAttention(unread = mapOf("both" to 3, "reads" to 1, "done" to 0, "gone" to 5))

        assertEquals(3, count)
    }
}
