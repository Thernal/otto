package io.thernal.otto.features.people.impl.domain.model

/** An invitation open for an hour: its [url], and the same as a QR's rows of `0` and `1`. */
data class Invite(
    val personId: String,
    val url: String,
    val qr: List<String>,
)
