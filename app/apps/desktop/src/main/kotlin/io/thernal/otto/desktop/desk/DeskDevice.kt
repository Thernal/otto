package io.thernal.otto.desktop.desk

/**
 * One row of Settings → Devices. [id] is the macId of a computer or the deviceId of a phone; [detail] is the platform
 * and the model or host, [status] when it was last heard from. [mark] says what is special about it ("This computer",
 * "Otto runs here"). The window offers [canRename] and [canRemove] only where the daemon will do it.
 */
data class DeskDevice(
    val id: String,
    val kind: DeskDeviceKind,
    val name: String,
    val detail: String,
    val status: String,
    val isOnline: Boolean,
    val mark: String? = null,
    /** A computer's test phone, as its third line: "Test phone: Pixel 7a", "No test phone connected". */
    val note: String? = null,
    val canRename: Boolean = false,
    val canRemove: Boolean = false,
)
