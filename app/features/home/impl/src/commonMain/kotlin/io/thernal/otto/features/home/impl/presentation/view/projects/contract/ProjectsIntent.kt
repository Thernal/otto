package io.thernal.otto.features.home.impl.presentation.view.projects.contract

sealed interface ProjectsIntent {
    data class Toggle(
        val name: String,
    ) : ProjectsIntent
}
