package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import io.thernal.otto.features.otto.api.domain.model.OttoHandedFile
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.otto.impl.domain.model.OttoFileOpening
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesState
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFilePhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class OttoFilesLogicTest {
    private val handed = MutableStateFlow(emptyList<OttoHandedFile>())
    private val saved = MutableStateFlow(emptySet<String>())
    private val ottoFileRepository = mock<OttoFileRepository> {
        every { savedIds() } returns saved
        every { handed() } returns handed
    }
    private val file = OttoFileItem(
        fileId = "f1",
        name = "plan.md",
        mime = "text/markdown",
        size = "2 KB",
        kind = OttoFileKind.Markdown,
        title = null,
        path = "~/plan.md",
    )

    @Test
    fun `the file the page was opened for is shown once it is here, and only once`() = runTest {
        every { ottoFileRepository.open("f1") } returns flowOf(OttoFileOpening.Saved(path = "/otto-files/f1/plan.md"))
        val plan = OttoHandedFile(
            messageId = "m1",
            fileId = "f1",
            name = "plan.md",
            mime = "text/markdown",
            size = 2048,
            title = null,
            path = "~/plan.md",
            createdAt = 1,
        )

        storeTest(OttoFilesState(), OttoFilesLogic(ottoFileRepository, first = "f1")) {
            skipAll()
            handed.value = listOf(plan)
            testScheduler.runCurrent()
            skip()
            expectEffect(OttoFilesEffect.Opened(file = file, path = "/otto-files/f1/plan.md"))
            assertEquals(listOf(file), state.files.toList())

            handed.value = listOf(plan, plan.copy(messageId = "m2", fileId = "f2"))
            testScheduler.runCurrent()
            skipAll()
            expectNoItems()
        }
    }

    @Test
    fun `the saved files are known from the start`() = runTest {
        saved.value = setOf("f1")

        storeTest(OttoFilesState(), OttoFilesLogic(ottoFileRepository)) {
            skipAll()

            assertEquals(expected = OttoFilePhase.Saved, actual = state.phaseOf("f1"))
            assertEquals(expected = OttoFilePhase.OnMac, actual = state.phaseOf("f2"))
        }
    }

    @Test
    fun `a tap downloads and then shows the saved copy`() = runTest {
        every { ottoFileRepository.open("f1") } returns flowOf(
            OttoFileOpening.Downloading(done = 0, total = 2),
            OttoFileOpening.Downloading(done = 1, total = 2),
            OttoFileOpening.Saved(path = "/otto-files/f1/plan.md"),
        )

        storeTest(OttoFilesState(), OttoFilesLogic(ottoFileRepository)) {
            testScheduler.runCurrent()
            skipAll()
            send(OttoFilesIntent.Open(file))
            skip(count = 3)

            assertEquals(
                expected = OttoFilesEffect.Opened(file = file, path = "/otto-files/f1/plan.md"),
                actual = nextEffect(),
            )
            assertEquals(expected = emptyMap(), actual = state.progress)
            expectNoItems()
        }
    }

    @Test
    fun `a file whose node is gone is gone`() = runTest {
        every { ottoFileRepository.open("f1") } returns flowOf(OttoFileOpening.Gone)

        storeTest(OttoFilesState(), OttoFilesLogic(ottoFileRepository)) {
            testScheduler.runCurrent()
            skipAll()
            send(OttoFilesIntent.Open(file))
            skipAll()

            assertEquals(expected = OttoFilePhase.Gone, actual = state.phaseOf("f1"))
        }
    }

    @Test
    fun `a file that does not match is said so and and can be tried again`() = runTest {
        every { ottoFileRepository.open("f1") } returns flowOf(OttoFileOpening.Corrupt)

        storeTest(OttoFilesState(), OttoFilesLogic(ottoFileRepository)) {
            testScheduler.runCurrent()
            skipAll()
            send(OttoFilesIntent.Open(file))
            skip()

            assertEquals(expected = OttoFilesEffect.NotOpened(isCorrupt = true), actual = nextEffect())
            assertEquals(expected = OttoFilePhase.Failed, actual = state.phaseOf("f1"))
        }
    }

    @Test
    fun `a database that cannot be read fails the tap`() = runTest {
        every { ottoFileRepository.open("f1") } returns flow { error("offline") }

        storeTest(OttoFilesState(), OttoFilesLogic(ottoFileRepository)) {
            testScheduler.runCurrent()
            skipAll()
            send(OttoFilesIntent.Open(file))
            skip()

            assertEquals(expected = OttoFilesEffect.NotOpened(isCorrupt = false), actual = nextEffect())
            assertEquals(expected = OttoFilePhase.Failed, actual = state.phaseOf("f1"))
        }
    }
}
