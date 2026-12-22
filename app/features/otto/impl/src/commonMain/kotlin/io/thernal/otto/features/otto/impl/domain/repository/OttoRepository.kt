package io.thernal.otto.features.otto.impl.domain.repository

import io.thernal.otto.features.otto.api.domain.model.OttoSharedLocal
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionOutcome
import io.thernal.otto.features.otto.impl.domain.model.OttoAssistant
import io.thernal.otto.features.otto.impl.domain.model.OttoSayCommand
import io.thernal.otto.features.otto.impl.domain.model.OttoUpload
import io.thernal.otto.features.otto.impl.domain.model.OttoManager
import io.thernal.otto.features.otto.impl.domain.model.OttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoProfile
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto
import io.thernal.otto.features.otto.impl.domain.model.OttoReply
import io.thernal.otto.features.otto.impl.domain.model.OttoTask
import kotlinx.coroutines.flow.Flow

/**
 * The chat with Otto: the whole text history kept on the phone, Otto's state and its tasks. Messages come from the
 * inbox and, once, from the history on Otto's Mac; the phone's own go out as the signed `tell` command.
 */
@Suppress("TooManyFunctions") // The chat's reads, its commands, the tasks, how far each was read and the cards.
interface OttoRepository {
    /** Whether a task waits for the owner or has messages not read. */
    fun hasTaskNews(): Flow<Boolean>

    fun assistant(): Flow<OttoAssistant?>

    /** The computers that run an Otto the chat may be with: a local Otto is not one. */
    fun assistantMacIds(): Flow<Set<String>>

    /** The computers that run a local Otto, its computer's alone, each with its state. */
    fun localOttos(): Flow<Map<String, OttoSharedLocal>>

    /** Every computer's Otto, the one the chat is with marked, each with how many of its chats wait on the owner. */
    fun managers(): Flow<List<OttoManager>>

    /** The chat is with [macId]'s Otto from now on: its messages show, and what is written goes to it. */
    suspend fun chooseManager(macId: String)

    /**
     * How many main chats wait on the owner, by manager: a profile's chat waits when its newest word asks. A message
     * from before the phone told the managers apart counts for the manager the chat is with.
     */
    fun waiting(): Flow<Map<String, Int>>

    /** Every task the phone has seen, the latest change first; a task the Mac swept stays here. */
    fun tasks(): Flow<List<OttoTask>>

    /**
     * The newest [limit] messages, oldest first — of the task [taskId] only, when given; with none, the main chat's:
     * those with no task are the active profile's only.
     */
    fun messages(
        limit: Int,
        taskId: String?,
    ): Flow<List<OttoMessage>>

    suspend fun message(id: String): OttoMessage?

    /** Messages whose text holds [query], newest first, at most [limit]; across the whole history. */
    fun search(
        query: String,
        limit: Int,
    ): Flow<List<OttoMessage>>

    /** How many messages — of the task [taskId] only, when given, else the main chat's — are as new as [createdAt] or newer. */
    suspend fun countSince(
        createdAt: Long,
        taskId: String?,
    ): Int

    /** Each task's newest message, by the task's id; a task with none is not in the map. */
    fun newestMessages(): Flow<Map<String, OttoMessage>>

    /** How many messages of Otto and the daemon in each task the owner has not read, by the task's id; none: absent. */
    fun unreadCounts(): Flow<Map<String, Int>>

    /** The owner has read the task's messages up to [readAt], a message's `createdAt`; never moves back. */
    suspend fun markRead(
        taskId: String,
        readAt: Long,
    )

    /** Each profile's newest line of the main chat; a profile with none is not in the map. */
    fun newestMainMessages(): Flow<Map<OttoProfile, OttoMessage>>

    /** The profile whose chat is shown; personal until the owner switches. */
    fun profile(): Flow<OttoProfile>

    suspend fun setProfile(profile: OttoProfile)

    /**
     * Shown at once, with the message it answers ([replyTo]) when it does; `true` once Otto's Mac took it. In the main
     * chat ([taskId] null) it is the active profile's. [photos] go to the Mac first and ride with it; a message of photos
     * alone has a blank [text]. [files] are already in Storage ([uploadFile]): only their nodes are written.
     */
    suspend fun send(
        text: String,
        taskId: String?,
        replyTo: OttoReply? = null,
        photos: List<OttoPhoto> = emptyList(),
        files: List<OttoUpload> = emptyList(),
    ): Boolean

    /** A key for a file about to be uploaded: the name of its Storage object and of its `/uploads` node. */
    fun newFileId(): String

    /**
     * Streams [file] from the phone to Storage under Otto's Mac: the fraction done, 0 to 1, completing once it is
     * there. Fails when the upload does or no Mac is known; collecting it again starts it over.
     */
    fun uploadFile(file: OttoUpload): Flow<Float>

    /** Takes [file] back out of Storage, best effort: one the owner removed from the draft. */
    suspend fun discardFile(file: OttoUpload)

    /** [uploadFile] to computer [macId], for another chat than Otto's (an agent's). */
    fun uploadFileTo(
        macId: String,
        file: OttoUpload,
    ): Flow<Float>

    /** [photo] to computer [macId]'s `/uploads`; its id. Throws when the server does not take it in time. */
    suspend fun uploadPhotoTo(
        macId: String,
        photo: OttoPhoto,
    ): String

    /** Takes upload [id] back out of computer [macId]'s `/uploads`, best effort. */
    suspend fun discardUpload(
        macId: String,
        id: String,
    )

    /** A message that did not go, again. */
    suspend fun resend(id: String): Boolean

    /**
     * Signs a message's key as this phone's own command and sends it to its computer. Throws unless that computer ran
     * it; a name a key may not send is not sent.
     */
    suspend fun runSayCommand(command: OttoSayCommand)

    /** Throws when not sent. */
    suspend fun interrupt()

    /** Throws when not sent. */
    suspend fun renew()

    /** Every action card the phone has seen, oldest first; one the Mac swept stays here. */
    fun actions(): Flow<List<OttoAction>>

    /** Whether this phone has a secure lock screen: a card runs only on one, and nothing is asked per Run. */
    fun isScreenLockSet(): Boolean

    /**
     * Runs [action] on its Mac with [inputs] — `{ inputId: value }` — signing the phone's own digest of it, not the
     * Mac's. Nothing is sent from a phone with no screen lock, for a card that is not open, is past its time or whose
     * digest differs, or for inputs that are not as the card asks. Throws when not sent.
     */
    suspend fun runAction(
        action: OttoAction,
        inputs: Map<String, String>,
    ): OttoActionOutcome

    /** Closes the open card [action] unrun. Throws when not sent. */
    suspend fun declineAction(action: OttoAction): OttoActionOutcome

    /** Moves Otto's messages from the inbox and keeps the tasks, for the app's run; fetches the history once. */
    suspend fun sync()
}
