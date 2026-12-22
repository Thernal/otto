package io.thernal.otto.desktop.desk

/** Otto's Mac as the top bar's slot shows it: online, or offline with the age of what is shown. */
data class DeskMac(
    val isOnline: Boolean,
    val age: String,
    val description: String,
    val name: String = "Otto",
    /** The board is read from the database: no daemon on this computer. */
    val isRemote: Boolean = false,
)
