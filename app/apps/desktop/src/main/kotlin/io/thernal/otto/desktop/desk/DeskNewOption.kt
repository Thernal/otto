package io.thernal.otto.desktop.desk

import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Shield
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.User

/** An option of a new agent, in the order the "/" menu and the keys above the input show them. */
enum class DeskNewOption(
    val command: String,
    val title: String,
    val icon: ImageVector,
) {
    Computer(command = "/computer", title = "Computer", icon = Lucide.Monitor),
    Repo(command = "/repo", title = "Repo", icon = Lucide.Folder),
    Model(command = "/model", title = "Model", icon = Lucide.Sparkles),
    Permission(command = "/permissions", title = "Permission mode", icon = Lucide.Shield),
    Branch(command = "/branch", title = "Branch", icon = Lucide.GitBranch),
    Account(command = "/account", title = "Account", icon = Lucide.User),
}
