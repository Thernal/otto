package io.thernal.otto.features.otto.impl.data.source

import java.util.logging.Logger

actual fun ottoLog(): OttoLog {
    val logger = Logger.getLogger(NAME)
    return OttoLog { message -> logger.warning(message) }
}

private const val NAME = "Otto"
