package io.thernal.otto.features.otto.impl.presentation.view.otto.contract

import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoState
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMacItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoManagerItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoPlace
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Otto's page: [place] is what it shows of Otto, [mac] the computer it runs on, `null` until known. [managers]: every
 * computer's Otto, listed while [isChoosingManager].
 */
data class OttoState(
    val place: OttoPlace = OttoPlace.Unknown,
    val phase: OttoPhase = OttoPhase.Offline,
    val mac: OttoMacItem? = null,
    val managers: ImmutableList<OttoManagerItem> = persistentListOf(),
    val isChoosingManager: Boolean = false,
)
