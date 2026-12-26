package io.thernal.otto.features.people.impl.presentation.view.answer.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.impl.domain.model.RequestProject
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * The [request] as its computer has it now, absent once it is gone. Allowed work goes to [path], one of the computer's
 * [projects]. [isChoosing] while the owner picks one, [isAskingAlways] while they are asked about for good,
 * [isSending] while an answer is on its way: the keys rest.
 */
@Immutable
data class AnswerState(
    val isLoaded: Boolean = false,
    val request: PersonRequest? = null,
    val projects: ImmutableList<RequestProject> = persistentListOf(),
    val path: String? = null,
    val isChoosing: Boolean = false,
    val isAskingAlways: Boolean = false,
    val isSending: Boolean = false,
) {
    val project: String?
        get() = projects.firstOrNull { project -> project.path == path }?.name ?: path?.substringAfterLast('/')
}
