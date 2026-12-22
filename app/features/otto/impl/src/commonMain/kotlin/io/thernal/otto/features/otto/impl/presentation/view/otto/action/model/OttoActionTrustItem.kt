package io.thernal.otto.features.otto.impl.presentation.view.otto.action.model

/** Whether the phone vouches for a card as its Mac's; only a [Verified] one shows its inputs and Run. */
enum class OttoActionTrustItem {
    Verified,
    NoPin,
    OtherKey,
    Unsigned,
    Forged,
}
