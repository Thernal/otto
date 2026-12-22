package io.thernal.otto.features.sessions.impl.presentation.view.load.model

/**
 * A computer's memory, in GB as written, and its build slot: [slot] is who holds it and since when, `null` while it
 * is free. [computer] is `null` when only one computer reports.
 */
data class LoadMemory(
    val macId: String,
    val computer: String?,
    val usedGb: String,
    val totalGb: String,
    val percent: Int,
    val slot: String?,
)
