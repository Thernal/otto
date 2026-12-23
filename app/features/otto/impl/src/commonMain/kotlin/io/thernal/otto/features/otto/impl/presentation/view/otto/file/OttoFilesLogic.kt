package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.otto.impl.domain.model.OttoFileOpening
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesEffect
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesIntent
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.contract.OttoFilesState
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.mapper.toOttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFilePhase
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet

/**
 * The files agents handed the owner: which are saved on this phone, and the one being opened — the [first] at once; a tap on a card takes
 * the file from the database once, then shows the phone's copy. A file whose node is gone is said to be gone; one
 * that did not open can be tapped again.
 */
internal class OttoFilesLogic(
    private val ottoFileRepository: OttoFileRepository,
    private var first: String? = null,
) : Logic<OttoFilesState, OttoFilesIntent, OttoFilesEffect> {
    private typealias Scope = StoreScope<OttoFilesState, OttoFilesEffect>

    override fun Scope.onStart() {
        observe(ottoFileRepository.savedIds()) { ids -> setState { copy(saved = ids.toImmutableSet()) } }
        observe(ottoFileRepository.handed()) { files ->
            val items = files.map { file -> file.toOttoFileItem() }.toImmutableList()
            setState { copy(isLoaded = true, files = items) }
            openFirst(files = items)
        }
    }

    /** The file the page was opened for is shown once, when it is here. */
    private fun Scope.openFirst(files: List<OttoFileItem>) {
        val file = files.firstOrNull { file -> file.fileId == first } ?: return
        first = null
        open(file = file)
    }

    override fun Scope.onIntent(intent: OttoFilesIntent) {
        when (intent) {
            is OttoFilesIntent.Open -> open(file = intent.file)
        }
    }

    private fun Scope.open(file: OttoFileItem) {
        if (state.progress[file.fileId] is OttoFilePhase.Downloading) {
            return
        }
        launch {
            safeCall {
                ottoFileRepository.open(fileId = file.fileId).collect { step -> take(file = file, step = step) }
            }.onFailure {
                phase(fileId = file.fileId, phase = OttoFilePhase.Failed)
                emit(OttoFilesEffect.NotOpened(isCorrupt = false))
            }
        }
    }

    private fun Scope.take(
        file: OttoFileItem,
        step: OttoFileOpening,
    ) {
        when (step) {
            is OttoFileOpening.Downloading -> phase(
                fileId = file.fileId,
                phase = OttoFilePhase.Downloading(progress = step.done.toFloat() / step.total.coerceAtLeast(1)),
            )

            is OttoFileOpening.Saved -> {
                phase(fileId = file.fileId, phase = null)
                emit(OttoFilesEffect.Opened(file = file, path = step.path))
            }

            OttoFileOpening.Gone -> phase(fileId = file.fileId, phase = OttoFilePhase.Gone)

            OttoFileOpening.Corrupt -> {
                phase(fileId = file.fileId, phase = OttoFilePhase.Failed)
                emit(OttoFilesEffect.NotOpened(isCorrupt = true))
            }
        }
    }

    /** [phase] `null` forgets it: the file is saved, which the saved set says. */
    private fun Scope.phase(
        fileId: String,
        phase: OttoFilePhase?,
    ) {
        setState {
            val next = if (phase == null) {
                progress - fileId
            } else {
                progress + (fileId to phase)
            }
            copy(progress = next.toImmutableMap())
        }
    }
}
