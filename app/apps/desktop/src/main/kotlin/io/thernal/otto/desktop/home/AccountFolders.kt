package io.thernal.otto.desktop.home

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val DEFAULT_FOLDER = ".claude"

/**
 * The config folders of the owner's Claude accounts in [home]: those listed in `~/.config/otto/daemon.json`
 * (`accounts`), whatever they are called, then every folder there whose name starts with `.claude`.
 */
internal fun accountFolders(home: File): List<File> {
    val listed = runCatching {
        val settings = Json.parseToJsonElement(File(home, ".config/otto/daemon.json").readText()).jsonObject
        settings["accounts"]?.jsonObject?.values?.mapNotNull { it.jsonPrimitive.contentOrNull }
    }.getOrNull().orEmpty().map { if (it.startsWith("~")) File(home, it.drop(1).trimStart('/')) else File(it) }
    val named = home.listFiles { file -> file.name.startsWith(DEFAULT_FOLDER) }.orEmpty()
    return (listed + named).filter(File::isDirectory).distinct()
}

/**
 * How a shell line runs Claude Code with the account in [folder]. The default folder's runs with `CLAUDE_CONFIG_DIR`
 * not set: set to that very folder, Claude Code looks for its sign-in in another place.
 */
internal fun claudeCommand(folder: File, home: File): String = when (folder) {
    File(home, DEFAULT_FOLDER) -> "env -u CLAUDE_CONFIG_DIR claude"
    else -> "CLAUDE_CONFIG_DIR='${folder.path.replace("'", "'\\''")}' claude"
}
