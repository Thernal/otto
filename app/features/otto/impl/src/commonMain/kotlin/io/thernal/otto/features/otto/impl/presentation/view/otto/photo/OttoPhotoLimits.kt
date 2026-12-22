package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

/** A photo's longer side in a message, at most, in pixels. */
internal const val OTTO_PHOTO_MAX_SIDE = 1920

/** 4,000,000 base64 characters are 3,000,000 bytes: the rules' limit on a node. */
internal const val OTTO_PHOTO_MAX_BYTES = 2_900_000

/** The JPEG quality, in percent, tried first; then lower by [OTTO_PHOTO_QUALITY_STEP] while the photo is too heavy. */
internal const val OTTO_PHOTO_START_QUALITY = 85
internal const val OTTO_PHOTO_QUALITY_STEP = 10
internal const val OTTO_PHOTO_MIN_QUALITY = 35
