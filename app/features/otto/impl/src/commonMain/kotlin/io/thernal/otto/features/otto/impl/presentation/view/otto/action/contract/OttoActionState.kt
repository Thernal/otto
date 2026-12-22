package io.thernal.otto.features.otto.impl.presentation.view.otto.action.contract

import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionSheetItem
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf

/** Every action card, by id, as they are now; and the sheet of the one being run, if any. */
data class OttoActionState(
    val cards: ImmutableMap<String, OttoActionItem> = persistentMapOf(),
    val sheet: OttoActionSheetItem? = null,
)
