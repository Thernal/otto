package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.protocol.ActionDto
import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.core.protocol.InboxMessageDto
import io.thernal.otto.core.protocol.FileUploadDto
import io.thernal.otto.core.protocol.TaskDto
import io.thernal.otto.core.protocol.UploadDto
import kotlinx.coroutines.flow.Flow

interface OttoRemoteDataSource {
    /** Otto's messages waiting in `/inbox/{deviceId}`, by their key, now and on every change; the rest are left. */
    fun messages(deviceId: String): Flow<Map<String, InboxMessageDto>>

    suspend fun remove(
        deviceId: String,
        ids: Set<String>,
    )

    /** `/assistant`; `null` while no Mac runs Otto. */
    fun assistants(): Flow<List<AssistantDto>>

    /** The computer whose Otto keeps the task; `null` when the task names none. */
    fun taskMacId(taskId: String): Flow<String?>

    /** `/tasks`, by id; one this version cannot read is left out. */
    fun tasks(): Flow<Map<String, TaskDto>>

    /** `/actions`, by id; one this version cannot read is left out. */
    fun actions(): Flow<Map<String, ActionDto>>

    fun newUploadId(): String

    /** `/uploads/{macId}/{id}`: completes when the server has it; offline it waits for the connection. */
    suspend fun upload(
        macId: String,
        id: String,
        upload: UploadDto,
    )

    /** The meta of a file at `/uploads/{macId}/{id}`: written first, with no bytes. */
    suspend fun uploadFileMeta(
        macId: String,
        id: String,
        meta: FileUploadDto,
    )

    /** One chunk of that file at `/uploads/{macId}/{id}/chunks/{key}`: [data] is standard base64. */
    suspend fun uploadFileChunk(
        macId: String,
        id: String,
        key: String,
        data: String,
    )

    /**
     * `/uploads/{macId}/{id}/lastChunkAt` at the server's time: the computer's sweep keeps an upload that still moves.
     * Rules older than it refuse it.
     */
    suspend fun touchUpload(
        macId: String,
        id: String,
    )

    /** Takes back an upload (a photo, or a file with its chunks) no Mac read; one already read is gone. */
    suspend fun withdrawUpload(
        macId: String,
        id: String,
    )
}
