package io.thernal.otto.features.otto.impl.presentation.view.otto.action.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

@Immutable
data class OttoActionRunItem(
    val program: String,
    val args: ImmutableList<OttoActionArgItem>,
    val cwd: String,
    val script: OttoActionScriptItem?,
)
