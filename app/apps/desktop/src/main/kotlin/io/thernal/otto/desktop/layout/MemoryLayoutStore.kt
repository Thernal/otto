package io.thernal.otto.desktop.layout

/** A store in memory: the tests', and the renders'. */
class MemoryLayoutStore(private var layout: StoredLayout = StoredLayout()) : LayoutStore {
    var saves: Int = 0
        private set

    override fun load(): StoredLayout = layout

    override fun save(layout: StoredLayout) {
        this.layout = layout
        saves++
    }
}
