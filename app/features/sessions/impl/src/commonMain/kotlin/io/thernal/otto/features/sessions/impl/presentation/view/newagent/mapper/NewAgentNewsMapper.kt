package io.thernal.otto.features.sessions.impl.presentation.view.newagent.mapper

import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentNews
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentRepos

internal fun NewAgentState.toNews(): List<NewAgentNews> {
    if (isCloning) {
        return listOf(NewAgentNews.Cloning(folder = toFolderName().orEmpty()))
    }
    val computer = computer ?: return listOf(NewAgentNews.NoComputer)
    if (!computer.isOnline) {
        return listOf(NewAgentNews.Offline(computer = computer.name))
    }
    val offered = repo
    val ofRepos = when (repos) {
        NewAgentRepos.Loading -> NewAgentNews.Reading

        is NewAgentRepos.Failed -> NewAgentNews.Unread(reason = repos.reason)

        is NewAgentRepos.Loaded -> if (offered != null && !offered.isPresent) {
            NewAgentNews.NotCloned(remote = offered.remote, path = offered.path)
        } else {
            null
        }
    }
    val used = load?.used
    val budget = load?.budget
    val ofLoad = if (used != null && budget != null && used >= budget) {
        NewAgentNews.OverBudget(used = used, budget = budget)
    } else {
        null
    }
    // A folder of its own needs no list of repos.
    val ofFolder = path?.takeIf { isNew }?.let { made -> NewAgentNews.NewProject(path = made) }
    return listOfNotNull(ofFolder ?: ofRepos, ofLoad)
}
