package io.thernal.otto.core.designsystem.foundation.color

/** The hue of the Personal profile: the palette's teal. */
val DsColors.profilePersonal: DsHue
    get() = hue(PROFILE_PERSONAL_PLACE)

/** The hue of the Work profile: the palette's purple. */
val DsColors.profileWork: DsHue
    get() = hue(PROFILE_WORK_PLACE)

private const val PROFILE_WORK_PLACE = 3
private const val PROFILE_PERSONAL_PLACE = 5
