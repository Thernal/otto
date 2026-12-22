package io.thernal.otto.desktop.desk

/** What the new chat says of this start, in the phone's words. */
internal fun DeskNewAgent.toNews(): List<DeskNewNews> {
    if (isCloning) {
        return listOf(
            DeskNewNews(
                title = "Cloning ${folderName.orEmpty()}",
                kind = DeskNewNewsKind.Clone,
                text = "The agent opens by itself; a line over Agents says when it is ready.",
            ),
        )
    }
    if (opened != null) {
        return listOf(DeskNewNews(title = "Opening ${folderName.orEmpty()}…", kind = DeskNewNewsKind.Reading))
    }
    val computer = computer ?: return listOf(DeskNewNews("No computer is paired yet", DeskNewNewsKind.Problem))
    if (!computer.isOnline) {
        return listOf(DeskNewNews("${computer.name} is offline", DeskNewNewsKind.Problem))
    }
    val offered = repo
    val ofRepos = when (repos) {
        DeskRepos.Loading -> DeskNewNews("Reading its repos…", DeskNewNewsKind.Reading)
        is DeskRepos.Failed -> DeskNewNews("Its repos could not be read", DeskNewNewsKind.Unread, repos.reason)
        is DeskRepos.Loaded -> when {
            offered != null && offered.isPresent == false -> DeskNewNews(
                title = "Not on this computer — it is cloned first",
                kind = DeskNewNewsKind.Clone,
                text = offered.remote?.let { "From $it into ${offered.path}." }
                    ?: "No hub says where to clone ${offered.path} from.",
            )
            else -> null
        }
    }
    val used = computer.used
    val budget = computer.budget
    val ofLoad = if (used != null && budget != null && used >= budget) {
        DeskNewNews("Load $used of $budget — yours starts anyway", DeskNewNewsKind.Load, "Otto holds its own work.")
    } else {
        null
    }
    return listOfNotNull(ofRepos, ofLoad)
}
