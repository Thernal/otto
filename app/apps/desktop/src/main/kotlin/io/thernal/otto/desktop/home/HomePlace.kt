package io.thernal.otto.desktop.home

/** Where the owner was, for the way back and forward: a [page], and on a project's the terminal [term] shown there. */
data class HomePlace(
    val page: HomePage,
    val term: String? = null,
)

/** Whether [place] can still be shown: a closed terminal, or a look that is done, is there no more. */
fun HomeData.has(place: HomePlace): Boolean = when (val page = place.page) {
    is HomePage.Group -> group(page.key)?.let { group -> place.term == null || group.terms.any { it.key == place.term } } == true
    is HomePage.Look -> looks.any { it.key == page.key }
    HomePage.NewAgent, HomePage.Otto, HomePage.Settings, HomePage.Trees -> true
}
