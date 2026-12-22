package io.thernal.otto.features.sessions.impl.presentation.view.load.model

import androidx.compose.runtime.Immutable

/**
 * One agreement between managers: [topic] (`phoneTests`, `heavyBuilds`) runs [on] a computer's id or `own`, `null`
 * while nothing is agreed; [computer] is that computer's name, `null` when it is no longer listed.
 */
@Immutable
data class LoadAgreement(
    val topic: String,
    val on: String? = null,
    val computer: String? = null,
)
