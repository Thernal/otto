package io.thernal.otto.core.designsystem.components.computerline

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.designsystem.components.loadmeter.DsLoadSegment
import kotlinx.collections.immutable.ImmutableList

/**
 * What one computer's agents hold of its [budget], [used] in all, drawn by [segments]. [label] is the word beside the
 * ring ("Load"), [description] says the numbers and what a press opens.
 */
@Immutable
data class DsComputerLoad(
    val used: Int,
    val budget: Int,
    val segments: ImmutableList<DsLoadSegment>,
    val label: String,
    val description: String,
)
