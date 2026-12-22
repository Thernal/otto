package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto
import io.thernal.otto.features.otto.api.presentation.picker.OttoPickers

/** Otto's own photo and file pickers, lent to another feature's composer. */
class OttoPickersImpl : OttoPickers {
    @Composable
    override fun rememberPhotoPicker(onPicked: (OttoSharedPhoto) -> Unit): (() -> Unit)? {
        val picked by rememberUpdatedState(onPicked)
        return rememberOttoPhotoPicker { photo ->
            picked(OttoSharedPhoto(name = photo.name, mime = photo.mime, bytes = photo.bytes))
        }
    }

    @Composable
    override fun rememberFilePicker(onPicked: (OttoSharedFile) -> Unit): (() -> Unit)? {
        val picked by rememberUpdatedState(onPicked)
        return rememberOttoFilePicker { file ->
            picked(OttoSharedFile(uri = file.uri, name = file.name, mime = file.mime, size = file.size))
        }
    }
}
