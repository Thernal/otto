package io.thernal.otto.desktop.desk

/** Where one agreement between managers stands: [on] a computer's id or `own`, `null` while nothing is agreed. */
data class DeskAgreement(
    val on: String? = null,
    val name: String = "Not agreed",
)
