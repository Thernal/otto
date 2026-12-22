package io.thernal.otto.features.otto.impl.domain.model

/** A task that waits for the owner or has messages not read counts once. */
internal fun List<OttoTask>.countNeedingAttention(unread: Map<String, Int>): Int {
    return count { task -> task.state == OttoTaskState.Waiting || unread.getOrElse(task.id) { 0 } > 0 }
}
