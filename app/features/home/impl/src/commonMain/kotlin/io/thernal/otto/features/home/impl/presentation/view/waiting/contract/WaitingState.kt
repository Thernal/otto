package io.thernal.otto.features.home.impl.presentation.view.waiting.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingAsk
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingFile
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingRequest
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingRow
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * [requests] are what people ask, or had run without asking; [asks] are answered here; [needs] wait on the owner at their terminal; what [finished] stays until the owner says
 * done; [files] were handed over and not opened yet; [later] is what they put off. [sending] are the asks whose answer is on its way: their keys rest.
 */
@Immutable
data class WaitingState(
    val isLoaded: Boolean = false,
    val requests: ImmutableList<WaitingRequest> = persistentListOf(),
    val asks: ImmutableList<WaitingAsk> = persistentListOf(),
    val needs: ImmutableList<WaitingRow> = persistentListOf(),
    val finished: ImmutableList<WaitingRow> = persistentListOf(),
    val later: ImmutableList<WaitingRow> = persistentListOf(),
    val files: ImmutableList<WaitingFile> = persistentListOf(),
    val sending: ImmutableList<String> = persistentListOf(),
) {
    val isEmpty: Boolean
        get() = requests.isEmpty() && asks.isEmpty() && needs.isEmpty() && files.isEmpty() &&
            finished.isEmpty() && later.isEmpty()
}
