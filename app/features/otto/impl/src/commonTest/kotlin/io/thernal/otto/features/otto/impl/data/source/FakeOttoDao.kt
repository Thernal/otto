package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.features.otto.impl.data.model.OttoFileEntity
import io.thernal.otto.features.otto.impl.data.model.OttoMessageEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** The DAO's contract in memory: a message stored once stays as it is. */
class FakeOttoDao : OttoDao {
    val messages = MutableStateFlow<List<OttoMessageEntity>>(emptyList())
    val files = MutableStateFlow<List<OttoFileEntity>>(emptyList())

    override suspend fun insertMessages(messages: List<OttoMessageEntity>) {
        this.messages.update { current ->
            val ids = current.map { message -> message.id }.toSet()
            current + messages.filterNot { message -> message.id in ids }.distinctBy { message -> message.id }
        }
    }

    override fun observeHanded(limit: Int): Flow<List<OttoMessageEntity>> {
        return messages.map { stored ->
            stored.filter { message -> message.fileId != null }.sortedByDescending { it.createdAt }.take(limit)
        }
    }

    override suspend fun message(id: String): OttoMessageEntity? {
        return messages.value.firstOrNull { message -> message.id == id }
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

    override suspend fun file(fileId: String): OttoFileEntity? {
        return files.value.firstOrNull { file -> file.fileId == fileId }
    }

    override fun observeFiles(): Flow<List<OttoFileEntity>> {
        return files
    }

    override suspend fun upsertFile(file: OttoFileEntity) {
        files.update { current -> current.filterNot { saved -> saved.fileId == file.fileId } + file }
    }
}
