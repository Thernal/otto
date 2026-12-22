package io.thernal.otto.desktop.home

import io.thernal.otto.core.daemon.TabOrder
import kotlinx.coroutines.flow.Flow

/** What agents ask of the window's tabs: the [orders], how each is answered, and how the window comes [toFront]. */
class WindowTabs(
    val orders: Flow<TabOrder>,
    val onDone: suspend (TabOrder, String?) -> Unit,
    val toFront: () -> Unit,
)

/** Does [order] with its tab of [data]; the answer is why it was not done, `null` when it was. */
fun takeOrder(order: TabOrder, data: HomeData, state: HomeState, terminals: TermHost, toFront: () -> Unit): String? {
    val key = "${order.macId}/${order.sessionId}"
    val term = data.term(key)
    val group = data.groupOf(key)
    if (term == null || group == null) return "it has no tab in the window"
    when (order.action) {
        TabOrder.Action.Focus -> {
            openTerm(state, group, term)
            toFront()
        }
        TabOrder.Action.Close -> {
            if (group.hiddenTerms.any { it.key == key }) return "its tab is closed already"
            hideTabs(listOf(term), state, terminals)
        }
    }
    return null
}
