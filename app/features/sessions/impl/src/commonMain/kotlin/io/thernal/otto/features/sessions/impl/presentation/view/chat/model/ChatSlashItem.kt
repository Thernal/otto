package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import io.thernal.otto.features.sessions.impl.domain.model.SlashSource

/** A row of the `/` menu: [name] without the `/`; [isDialog] typed bare, it opens a dialog on the computer. */
data class ChatSlashItem(
    val name: String,
    val description: String,
    val source: SlashSource,
    val isDialog: Boolean,
)
