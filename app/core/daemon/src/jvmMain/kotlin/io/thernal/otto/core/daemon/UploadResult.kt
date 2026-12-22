package io.thernal.otto.core.daemon

import kotlinx.serialization.json.JsonObject

/** How giving the daemon a file ended. */
sealed interface UploadResult {
    /** Kept on this Mac; [attachment] is what the message to Otto carries. */
    data class Uploaded(val attachment: JsonObject) : UploadResult

    /** The daemon does not know uploads yet (it runs an older build): the app keeps the file itself. */
    data object OldDaemon : UploadResult

    /** The daemon refused it — too big, or it could not write it; [reason] in its words. */
    data class Failed(val reason: String) : UploadResult
}
