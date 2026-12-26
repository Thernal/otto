package io.thernal.otto.features.settings.impl.presentation.view.settings.model

import androidx.compose.runtime.Immutable

/** A person who may ask the owner's computers for work, [isIn] once let in; [always] commands run without asking. */
@Immutable
data class PersonItem(
    val id: String,
    val name: String,
    val isIn: Boolean,
    val always: Int,
)
