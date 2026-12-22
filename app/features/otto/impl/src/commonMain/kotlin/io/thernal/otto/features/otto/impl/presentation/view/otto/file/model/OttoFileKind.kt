package io.thernal.otto.features.otto.impl.presentation.view.otto.file.model

/** What a file is, from its type and its extension: [Markdown] and [Text] open in the app, the rest in another app. */
enum class OttoFileKind {
    Markdown,
    Text,
    Image,
    Pdf,
    Other,
    ;

    val isViewable: Boolean
        get() = this == Markdown || this == Text
}
