package io.thernal.otto.features.otto.impl.presentation.view.otto.file.model

import androidx.compose.runtime.Immutable

/** The file a message hands the owner: [size] as text, [path] the Mac's copy. */
@Immutable
data class OttoFileItem(
    val fileId: String,
    val name: String,
    val mime: String,
    val size: String,
    val kind: OttoFileKind,
    val title: String?,
    val path: String?,
)
