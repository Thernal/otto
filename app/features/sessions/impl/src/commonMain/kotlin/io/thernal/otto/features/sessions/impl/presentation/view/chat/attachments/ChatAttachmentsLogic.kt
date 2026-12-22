package io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments

import io.thernal.otto.core.protocol.FILE_UPLOAD_MAX_BYTES
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_attach_full
import otto.features.sessions.impl.generated.resources.chat_file_too_large
import otto.features.sessions.impl.generated.resources.chat_file_unreadable
import otto.features.sessions.impl.generated.resources.chat_photo_not_sent
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.CHAT_ATTACHMENTS
import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.ChatAttachmentsEffect
import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.ChatAttachmentsIntent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.attachments.contract.ChatAttachmentsState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAttachment
import kotlin.math.roundToInt
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job

/**
 * The photos and files on an agent's next message, as Otto's chat keeps its own: each goes up to the agent's computer
 * ([macId]'s `/uploads`) the moment it is chosen, through Otto's upload; one that did not go can be sent again, one
 * taken off is taken back from the server. At most four go on one message.
 */
internal class ChatAttachmentsLogic(
    private val macId: String,
    private val ottoSharedRepository: OttoSharedRepository,
) : Logic<ChatAttachmentsState, ChatAttachmentsIntent, ChatAttachmentsEffect> {
    private typealias Scope = StoreScope<ChatAttachmentsState, ChatAttachmentsEffect>

    /** What each was chosen from, by its id, so a failed one can go again. */
    private val photos = mutableMapOf<String, OttoSharedPhoto>()
    private val files = mutableMapOf<String, OttoSharedFile>()

    /** The uploads in flight, by id. */
    private val uploads = mutableMapOf<String, Job>()

    override fun Scope.onIntent(intent: ChatAttachmentsIntent) {
        when (intent) {
            is ChatAttachmentsIntent.AddPhoto -> addPhoto(photo = intent.photo)

            is ChatAttachmentsIntent.AddFile -> addFile(file = intent.file)

            is ChatAttachmentsIntent.Retry -> upload(id = intent.id)

            is ChatAttachmentsIntent.Remove -> remove(id = intent.id)

            ChatAttachmentsIntent.Sent -> {
                val sent = state.items.filter { item -> item.uploadId != null }.map { item -> item.id }.toSet()
                photos.keys.removeAll(sent)
                files.keys.removeAll(sent)
                setState { copy(items = items.filterNot { item -> item.id in sent }.toImmutableList()) }
            }

            is ChatAttachmentsIntent.Restore -> setState { copy(items = (intent.items + items).toImmutableList()) }
        }
    }

    private fun Scope.addPhoto(photo: OttoSharedPhoto) {
        if (isFull()) {
            return
        }
        val id = ottoSharedRepository.newUploadId()
        photos[id] = photo
        put(item = ChatAttachment(id = id, name = photo.name, isPhoto = true, size = null))
    }

    private fun Scope.addFile(file: OttoSharedFile) {
        val size = file.size
        val refusal = when {
            size == null || size <= 0 -> Res.string.chat_file_unreadable
            size > FILE_UPLOAD_MAX_BYTES -> Res.string.chat_file_too_large
            else -> null
        }
        if (refusal != null) {
            emit(ChatAttachmentsEffect.Refused(reason = refusal.ui(file.name)))
            return
        }
        if (isFull()) {
            return
        }
        val id = ottoSharedRepository.newUploadId()
        files[id] = file
        put(item = ChatAttachment(id = id, name = file.name, isPhoto = false, size = size))
    }

    /** Four are on the message already: it is said so, and the fifth is not put on. */
    private fun Scope.isFull(): Boolean {
        val isFull = state.items.size >= CHAT_ATTACHMENTS
        if (isFull) {
            emit(ChatAttachmentsEffect.Refused(reason = Res.string.chat_attach_full.ui()))
        }
        return isFull
    }

    private fun Scope.put(item: ChatAttachment) {
        setState { copy(items = (items + item).toImmutableList()) }
        upload(id = item.id)
    }

    private fun Scope.upload(id: String) {
        val photo = photos[id]
        val file = files[id]
        if (photo == null && file == null) {
            return
        }
        uploads.remove(id)?.cancel()
        update(id = id) { item -> item.copy(percent = 0, isFailed = false) }
        uploads[id] = launch {
            val result = safeCall {
                if (photo != null) {
                    ottoSharedRepository.uploadPhoto(macId = macId, photo = photo)
                } else {
                    ottoSharedRepository.uploadFile(
                        macId = macId,
                        id = id,
                        file = requireNotNull(file),
                    ).collect { done ->
                        update(id = id) { item -> item.copy(percent = (done * PERCENT).roundToInt()) }
                    }
                    id
                }
            }
            val uploadId = result.getOrNull()
            update(id = id) { item -> item.copy(percent = null, uploadId = uploadId, isFailed = uploadId == null) }
            if (uploadId == null && photo != null) {
                emit(ChatAttachmentsEffect.Refused(reason = Res.string.chat_photo_not_sent.ui(photo.name)))
            }
        }
    }

    private fun Scope.remove(id: String) {
        val item = state.items.firstOrNull { attachment -> attachment.id == id } ?: return
        uploads.remove(id)?.cancel()
        photos.remove(id)
        files.remove(id)
        setState { copy(items = items.filterNot { attachment -> attachment.id == id }.toImmutableList()) }
        // A file's upload is under its own id even before it is whole; a photo's only once the server took it.
        val uploaded = item.uploadId ?: id.takeUnless { item.isPhoto } ?: return
        launch { ottoSharedRepository.discardUpload(macId = macId, id = uploaded) }
    }

    private fun Scope.update(
        id: String,
        change: (ChatAttachment) -> ChatAttachment,
    ) {
        setState {
            copy(
                items = items.map { item ->
                    if (item.id == id) {
                        change(item)
                    } else {
                        item
                    }
                }
                    .toImmutableList(),
            )
        }
    }
}

private const val PERCENT = 100
