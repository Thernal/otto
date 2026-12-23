package io.thernal.otto.features.home.impl.presentation.view.projects

import androidx.compose.runtime.Composable
import io.thernal.otto.core.navigation.api.presentation.navigator.LocalNavigator
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsCallbacks
import io.thernal.otto.features.sessions.api.presentation.navigation.GroupSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.NewAgentSharedRoute

/** The Projects place. [onArchive] shows the archive over it. */
@Composable
internal fun ProjectsView(onArchive: () -> Unit) {
    val viewModel = createViewModel<ProjectsViewModel>()
    val store = viewModel.store
    val navigator = LocalNavigator.current
    ProjectsContent(
        state = store.collectAsState(),
        onIntent = { intent -> store.postIntent(intent) },
        callbacks = ProjectsCallbacks(
            onProject = { project ->
                navigator.push(
                    GroupSharedRoute(
                        macId = project.macId,
                        project = project.id,
                        title = project.name,
                    ),
                )
            },
            onArchive = onArchive,
            onNewAgent = { project ->
                navigator.push(NewAgentSharedRoute(macId = project?.macId, path = project?.folder))
            },
        ),
    )
}
