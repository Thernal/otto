package io.thernal.otto.features.otto.impl.presentation.view.otto.action.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

/** A choice has [options]; a text is held to [limit] characters. */
@Immutable
data class OttoActionInputItem(
    val id: String,
    val label: String,
    val isChoice: Boolean,
    val placeholder: String?,
    val options: ImmutableList<String>,
    val limit: Int,
)
