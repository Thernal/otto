package io.thernal.otto.desktop.desk

/** A row of the column the ↑ ↓ keys can stand on; [key] names it. */
sealed interface DeskColumnRow {
    val key: String

    data object Otto : DeskColumnRow {
        override val key: String = "otto"
    }

    data class Folder(val folder: DeskFolder) : DeskColumnRow {
        override val key: String get() = folder.key
    }

    data class Agent(val agent: DeskAgentItem) : DeskColumnRow {
        override val key: String get() = agent.ref.key
    }

    data object Archive : DeskColumnRow {
        override val key: String = "archive"
    }

    data object Settings : DeskColumnRow {
        override val key: String = "settings"
    }
}
