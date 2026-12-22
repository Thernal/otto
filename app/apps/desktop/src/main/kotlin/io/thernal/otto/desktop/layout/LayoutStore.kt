package io.thernal.otto.desktop.layout

/** Where the layout is kept. */
interface LayoutStore {
    fun load(): StoredLayout

    fun save(layout: StoredLayout)
}
