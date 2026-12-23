package io.thernal.otto.features.sessions.impl.presentation.view.group.attach

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.UiString
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.protocol.FILE_UPLOAD_MAX_BYTES
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.sessions.impl.presentation.view.group.attach.contract.GroupAttachIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.attach.contract.GroupAttachState
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupEffect
import kotlin.math.roundToInt
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_file_too_large
import otto.features.sessions.impl.generated.resources.chat_file_unreadable
import otto.features.sessions.impl.generated.resources.chat_photo_not_sent
import otto.features.sessions.impl.generated.resources.sessions_not_sent
import otto.features.sessions.impl.generated.resources.sessions_rejected
import otto.features.sessions.impl.generated.resources.sessions_unanswered

/**
 * A photo or a file into a terminal: it goes up to the computer [macId], which puts its path into the session's prompt
 * and submits nothing. One at a time, in the order they were chosen.
 */
internal class GroupAttachLogic(
    private val macId: String,
    private val ottoSharedRepository: OttoSharedRepository,
    private val commandSharedRepository: CommandSharedRepository,
) : Logic<GroupAttachState, GroupAttachIntent, GroupEffect> {
    private typealias Scope = StoreScope<GroupAttachState, GroupEffect>

    private val turn = Mutex()

    override fun Scope.onIntent(intent: GroupAttachIntent) {
        val refusal = (intent as? GroupAttachIntent.File)?.file?.refusal()
        if (refusal != null) {
            emit(GroupEffect.Failed(reason = refusal))
            return
        }
        launch {
            turn.withLock {
                setState { GroupAttachState(name = intent.name()) }
                val failure = attach(intent = intent)
                setState { GroupAttachState() }
                failure?.let { reason -> emit(GroupEffect.Failed(reason = reason)) }
            }
        }
    }

    /** Why it did not get there; `null` once it did. */
    private suspend fun Scope.attach(intent: GroupAttachIntent): UiString? {
        val uploadId = safeCall { upload(intent = intent) }.getOrNull()
            ?: return Res.string.chat_photo_not_sent.ui(intent.name())
        val outcome = safeCall {
            commandSharedRepository.run(
                macId = macId,
                name = CommandName.AgentAttach,
                args = mapOf("sessionId" to intent.sessionId, "uploadIds" to uploadId),
            )
        }
            .getOrNull()
        val reason = when (outcome) {
            is CommandOutcome.Done -> return null
            is CommandOutcome.Failed -> Res.string.sessions_rejected.ui(outcome.error)
            is CommandOutcome.Rejected -> Res.string.sessions_rejected.ui(outcome.error)
            CommandOutcome.Unanswered -> Res.string.sessions_unanswered.ui()
            null -> Res.string.sessions_not_sent.ui()
        }
        // The computer deletes what it reads; what it never read is taken back here.
        ottoSharedRepository.discardUpload(macId = macId, id = uploadId)
        return reason
    }

    private suspend fun Scope.upload(intent: GroupAttachIntent): String {
        return when (intent) {
            is GroupAttachIntent.Photo -> ottoSharedRepository.uploadPhoto(macId = macId, photo = intent.photo)

            is GroupAttachIntent.File -> {
                val id = ottoSharedRepository.newUploadId()
                ottoSharedRepository.uploadFile(macId = macId, id = id, file = intent.file).collect { done ->
                    setState { copy(percent = (done * PERCENT).roundToInt()) }
                }
                id
            }
        }
    }
}

private fun GroupAttachIntent.name(): String {
    return when (this) {
        is GroupAttachIntent.Photo -> photo.name
        is GroupAttachIntent.File -> file.name
    }
}

/** Why the file is not sent at all; `null` when it may be. */
private fun OttoSharedFile.refusal(): UiString? {
    val bytes = size
    return when {
        bytes == null || bytes <= 0 -> Res.string.chat_file_unreadable.ui(name)
        bytes > FILE_UPLOAD_MAX_BYTES -> Res.string.chat_file_too_large.ui(name)
        else -> null
    }
}

private const val PERCENT = 100
