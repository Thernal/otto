package io.thernal.otto.features.home.impl.presentation.model

import androidx.compose.runtime.Immutable

/** How long ago, in the largest whole unit: 12 minutes, 3 hours, 2 days; [AgoUnit.Now] under a minute. */
@Immutable
data class Ago(
    val count: Long,
    val unit: AgoUnit,
)
