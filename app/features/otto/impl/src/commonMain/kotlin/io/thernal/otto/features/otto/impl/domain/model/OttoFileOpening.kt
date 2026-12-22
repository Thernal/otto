package io.thernal.otto.features.otto.impl.domain.model

/**
 * What opening a file is at. [Downloading]: [Downloading.done] of [Downloading.total] chunks read. [Saved]: the copy
 * on this phone is at [Saved.path]. [Gone]: no node holds it — another phone took it or it expired — it is still on the
 * Mac. [Corrupt]: what was read is not the file it should be; nothing was kept.
 */
sealed interface OttoFileOpening {
    data class Downloading(
        val done: Int,
        val total: Int,
    ) : OttoFileOpening

    data class Saved(
        val path: String,
    ) : OttoFileOpening

    data object Gone : OttoFileOpening

    data object Corrupt : OttoFileOpening
}
