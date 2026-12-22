package io.thernal.otto.features.otto.impl.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A file saved on this phone: where its copy is, and when it was saved. */
@Entity(tableName = "otto_file")
data class OttoFileEntity(
    @PrimaryKey val fileId: String,
    val path: String,
    val savedAt: Long,
)
