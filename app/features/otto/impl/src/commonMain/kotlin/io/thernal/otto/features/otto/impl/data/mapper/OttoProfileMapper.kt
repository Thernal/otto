package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.TaskDto
import io.thernal.otto.features.otto.impl.domain.model.OttoProfile

/** The wire's `personal` / `work`; absent or one this version does not know is [OttoProfile.Personal]. */
internal fun String?.toOttoProfile(): OttoProfile {
    return if (this == WORK) {
        OttoProfile.Work
    } else {
        OttoProfile.Personal
    }
}

/** What the entity's column and the `tell` command keep. */
internal fun OttoProfile.toWire(): String {
    return when (this) {
        OttoProfile.Personal -> PERSONAL
        OttoProfile.Work -> WORK
    }
}

/** The task's `profile`, else a daemon before profiles' `work: true`, else personal; one not known is personal. */
internal fun TaskDto.toWireProfile(): String {
    val isWork = if (profile == null) {
        isLegacyWork
    } else {
        profile == WORK
    }
    return if (isWork) {
        WORK
    } else {
        PERSONAL
    }
}

internal const val PERSONAL = "personal"
internal const val WORK = "work"

/** The column keeps `work` only: null stands for the personal chat, as on the wire. */
internal fun String?.toStoredProfile(): String? {
    return WORK.takeIf { this == WORK }
}
