package io.thernal.otto.desktop.desk

/**
 * A computer's memory ([size] as written, [percent] of it in use) and who holds its build slot, `null` while it is
 * free. [computer] is `null` when only one computer reports.
 */
data class DeskMemory(
    val computer: String?,
    val size: String,
    val percent: Int,
    val slot: String?,
)
