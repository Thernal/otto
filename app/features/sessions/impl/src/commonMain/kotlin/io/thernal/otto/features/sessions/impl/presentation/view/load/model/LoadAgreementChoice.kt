package io.thernal.otto.features.sessions.impl.presentation.view.load.model

import androidx.compose.runtime.Immutable

/** A computer an agreement can name, with the phone adb lists on it ([testPhone], `null` when none). */
@Immutable
data class LoadAgreementChoice(
    val macId: String,
    val name: String,
    val testPhone: String? = null,
)
