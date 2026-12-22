package io.thernal.otto.features.auth.impl.domain.model

/**
 * Where the user stands: [Unknown] until the stored session is read, then signed out, unpaired, paired with the
 * notifications step still ahead ([Notify]) or paired.
 */
enum class Access {
    Unknown,
    SignedOut,
    Unpaired,
    Notify,
    Paired,
}
