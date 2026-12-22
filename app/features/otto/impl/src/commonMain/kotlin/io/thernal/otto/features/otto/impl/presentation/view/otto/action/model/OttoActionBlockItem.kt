package io.thernal.otto.features.otto.impl.presentation.view.otto.action.model

enum class OttoActionBlockItem {
    Closed,
    Expired,
    Unverified,
    DigestMismatch,
    InvalidInput,
    NoScreenLock,

    /** The card changed while its sheet was open. */
    Changed,
}
