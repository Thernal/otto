package io.thernal.otto.features.sessions.impl.presentation.view.load.mapper

import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadWeight

internal fun Int.toLoadWeight(): DsLoadWeight {
    return when {
        this >= HEAVY_POINTS -> DsLoadWeight.Heavy
        this == NORMAL_POINTS -> DsLoadWeight.Normal
        else -> DsLoadWeight.Light
    }
}

private const val HEAVY_POINTS = 3
private const val NORMAL_POINTS = 2
