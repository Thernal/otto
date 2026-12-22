package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.features.otto.impl.data.model.OttoActionEntity
import io.thernal.otto.features.otto.impl.data.model.OttoFileEntity
import io.thernal.otto.features.otto.impl.data.model.OttoMessageEntity
import io.thernal.otto.features.otto.impl.data.model.OttoTaskEntity
import io.thernal.otto.features.otto.impl.data.model.OttoTaskReadEntity
import io.thernal.otto.features.otto.impl.data.model.OttoUnreadEntity
import io.thernal.otto.core.protocol.ChatRole
import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** The DAO's contract in memory: a message stored once stays as it is; a task or a card is replaced by its id. */
class FakeOttoDao : OttoDao {
    val messages = MutableStateFlow<List<OttoMessageEntity>>(emptyList())
    val tasks = MutableStateFlow<List<OttoTaskEntity>>(emptyList())
    val reads = MutableStateFlow<List<OttoTaskReadEntity>>(emptyList())
    val actions = MutableStateFlow<List<OttoActionEntity>>(emptyList())
    val files = MutableStateFlow<List<OttoFileEntity>>(emptyList())

    override suspend fun insertMessages(messages: List<OttoMessageEntity>) {
        this.messages.update { current ->
            val ids = current.map { message -> message.id }.toSet()
            current + messages.filterNot { message -> message.id in ids }.distinctBy { message -> message.id }
        }
    }

    override fun observeLatest(
        limit: Int,
        profile: String,
        macId: String?,
    ): Flow<List<OttoMessageEntity>> {
        return messages.map { all ->
            all.filter { message -> message.isInChatOf(profile) && message.isWith(macId) }.newest(limit)
        }
    }

    override fun observeLatestOfTask(
        taskId: String,
        limit: Int,
    ): Flow<List<OttoMessageEntity>> {
        return messages.map { all -> all.filter { message -> message.taskId == taskId }.newest(limit) }
    }

    override suspend fun message(id: String): OttoMessageEntity? {
        return messages.value.firstOrNull { message -> message.id == id }
    }

    override suspend fun setDelivery(
        id: String,
        delivery: OttoDelivery,
    ) {
        messages.update { all ->
            all.map { message ->
                if (message.id == id) {
                    message.copy(delivery = delivery)
                } else {
                    message
                }
            }
        }
    }

    override suspend fun deleteMessage(id: String) {
        messages.update { all -> all.filterNot { message -> message.id == id } }
    }

    /** SQLite's `LIKE` with `\\` escaping: case-insensitive for ASCII, `%` and `_` as wildcards unless escaped. */
    override fun search(
        pattern: String,
        limit: Int,
    ): Flow<List<OttoMessageEntity>> {
        val words = pattern.replace("\\%", "%").replace("\\_", "_").replace("\\\\", "\\")
        return messages.map { all ->
            all.filter { message -> message.text.contains(words, ignoreCase = true) }
                .sortedWith(
                    compareByDescending<OttoMessageEntity> { message ->
                        message.createdAt
                    }.thenByDescending { message -> message.id },
                )
                .take(limit)
        }
    }

    override suspend fun countSince(
        createdAt: Long,
        profile: String,
        macId: String?,
    ): Int {
        return messages.value.count { message ->
            message.isInChatOf(profile) && message.isWith(macId) && message.createdAt >= createdAt
        }
    }

    override suspend fun countSinceOfTask(
        taskId: String,
        createdAt: Long,
    ): Int {
        return messages.value.count { message -> message.taskId == taskId && message.createdAt >= createdAt }
    }

    override suspend fun task(id: String): OttoTaskEntity? {
        return tasks.value.firstOrNull { task -> task.id == id }
    }

    override suspend fun allTasks(): List<OttoTaskEntity> {
        return tasks.value
    }

    override suspend fun upsertTasks(tasks: List<OttoTaskEntity>) {
        this.tasks.update { current ->
            val ids = tasks.map { task -> task.id }.toSet()
            current.filterNot { task -> task.id in ids } + tasks
        }
    }

    override fun observeTasks(): Flow<List<OttoTaskEntity>> {
        return tasks.map { all -> all.sortedByDescending { task -> task.updatedAt } }
    }

    override fun observeNewestOfTasks(): Flow<List<OttoMessageEntity>> {
        return messages.map { all ->
            all.filter { message -> message.taskId != null }
                .groupBy { message -> message.taskId }
                .values
                .flatMap { ofTask ->
                    val newest = ofTask.maxOf { message -> message.createdAt }
                    ofTask.filter { message -> message.createdAt == newest }
                }
        }
    }

    override fun observeNewestOfProfiles(): Flow<List<OttoMessageEntity>> {
        return messages.map { all ->
            all.filter { message -> message.taskId == null }
                .groupBy { message -> message.profile ?: "personal" }
                .values
                .flatMap { ofProfile ->
                    val newest = ofProfile.maxOf { message -> message.createdAt }
                    ofProfile.filter { message -> message.createdAt == newest }
                }
        }
    }

    override fun observeNewestOfManagers(): Flow<List<OttoMessageEntity>> {
        return messages.map { all ->
            all.filter { message -> message.taskId == null }
                .groupBy { message -> (message.profile ?: "personal") to message.macId.orEmpty() }
                .values
                .flatMap { ofChat ->
                    val newest = ofChat.maxOf { message -> message.createdAt }
                    ofChat.filter { message -> message.createdAt == newest }
                }
        }
    }

    override fun observeUnread(since: Long): Flow<List<OttoUnreadEntity>> {
        return combine(messages, reads) { all, read ->
            val readAt = read.associate { entry -> entry.taskId to entry.readAt }
            all.filter { message -> message.role != ChatRole.Owner && message.taskId != null }
                .filter { message -> message.createdAt > maxOf(readAt[message.taskId] ?: 0L, since) }
                .groupBy { message -> message.taskId.orEmpty() }
                .map { (taskId, unread) -> OttoUnreadEntity(taskId = taskId, unread = unread.size) }
        }
    }

    override suspend fun readAt(taskId: String): Long? {
        return reads.value.firstOrNull { read -> read.taskId == taskId }?.readAt
    }

    override suspend fun upsertRead(read: OttoTaskReadEntity) {
        reads.update { current -> current.filterNot { entry -> entry.taskId == read.taskId } + read }
    }

    override suspend fun upsertActions(actions: List<OttoActionEntity>) {
        this.actions.update { current ->
            val ids = actions.map { action -> action.id }.toSet()
            current.filterNot { action -> action.id in ids } + actions
        }
    }

    override fun observeActions(): Flow<List<OttoActionEntity>> {
        return actions.map { all -> all.sortedWith(compareBy({ action -> action.createdAt }, { action -> action.id })) }
    }

    override suspend fun file(fileId: String): OttoFileEntity? {
        return files.value.firstOrNull { file -> file.fileId == fileId }
    }

    override fun observeFiles(): Flow<List<OttoFileEntity>> {
        return files
    }

    override suspend fun upsertFile(file: OttoFileEntity) {
        files.update { current -> current.filterNot { saved -> saved.fileId == file.fileId } + file }
    }

    /** A message with no task is in the chat of its profile only; one in a thread is in every profile's list. */
    private fun OttoMessageEntity.isInChatOf(profile: String): Boolean {
        val own = this.profile ?: "personal"
        return taskId != null || own == profile
    }

    /** In the chat of the manager [macId]: one kept with no manager is in every manager's; no manager shows all. */
    private fun OttoMessageEntity.isWith(macId: String?): Boolean {
        return macId == null || this.macId == null || this.macId == macId
    }

    private fun List<OttoMessageEntity>.newest(limit: Int): List<OttoMessageEntity> {
        return sortedWith(compareBy({ message -> message.createdAt }, { message -> message.id })).takeLast(limit)
    }
}
