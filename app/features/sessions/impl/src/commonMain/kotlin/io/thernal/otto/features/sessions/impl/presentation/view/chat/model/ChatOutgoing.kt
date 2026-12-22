package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * A message sent from the phone, shown from the tap until the transcript holds it. [sentAt] is the phone's clock;
 * [time] `11:44`, as the thread shows it. [files]: the names of the photos and files it carries, [uploadIds] where
 * they wait on the server for the computer.
 */
data class ChatOutgoing(
    val id: String,
    val text: String,
    val sentAt: Long,
    val time: String,
    val delivery: ChatDelivery,
    val files: ImmutableList<String> = persistentListOf(),
    val uploadIds: ImmutableList<String> = persistentListOf(),
)
