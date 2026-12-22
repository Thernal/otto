package io.thernal.otto.features.home.impl.presentation.mapper

import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Now, and again every half minute, so ages move and an offline computer turns up while the screen is open. */
internal fun ticks(clock: Clock): Flow<Instant> {
    return flow {
        while (true) {
            emit(clock.now())
            delay(TICK)
        }
    }
}

private val TICK = 30.seconds
