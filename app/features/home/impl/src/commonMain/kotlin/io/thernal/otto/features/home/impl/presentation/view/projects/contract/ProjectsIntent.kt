package io.thernal.otto.features.home.impl.presentation.view.projects.contract

sealed interface ProjectsIntent {
    /** Shows the projects of the computer [macId], or folds them away. */
    data class Toggle(
        val macId: String,
    ) : ProjectsIntent

    /** The project [id] of the computer [macId] is called [name] on this phone; blank: as its folder again. */
    data class NameProject(
        val macId: String,
        val id: String,
        val name: String,
    ) : ProjectsIntent

    data class NameComputer(
        val macId: String,
        val name: String,
    ) : ProjectsIntent
}
