package io.thernal.otto.features.home.impl.presentation.view.projects.contract

sealed interface ProjectsIntent {
    /** Shows the projects of the computer [macId], or folds them away. */
    data class Toggle(
        val macId: String,
    ) : ProjectsIntent
}
