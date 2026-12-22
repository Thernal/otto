package io.thernal.otto.features.otto.impl.presentation.view.viewer

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import io.thernal.otto.features.otto.impl.presentation.view.viewer.contract.OttoViewerState

/** Reads the start of the saved file [fileId]; the file is data to show, nothing in it is run. */
internal class OttoViewerLogic(
    private val fileId: String,
    private val ottoFileRepository: OttoFileRepository,
) : Logic<OttoViewerState, Nothing, Nothing> {
    private typealias Scope = StoreScope<OttoViewerState, Nothing>

    override fun Scope.onStart() {
        launch {
            val saved = safeCall { ottoFileRepository.saved(fileId = fileId) }.getOrNull()
            setState {
                copy(isLoaded = true, path = saved?.path, text = saved?.text.orEmpty(), isCut = saved?.isCut == true)
            }
        }
    }

    override fun Scope.onIntent(intent: Nothing) {
        // The viewer takes no intent.
    }
}
