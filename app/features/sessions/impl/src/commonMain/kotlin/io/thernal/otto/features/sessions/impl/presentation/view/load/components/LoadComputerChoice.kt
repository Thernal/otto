package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.load_choose
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.OverlayDropdown
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadComputer
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

/**
 * The computer whose load is shown, under the head's title. While more than one reports a budget it carries a chevron
 * and opens a menu of [choices]; the one shown is ticked.
 */
@Composable
internal fun LoadComputerChoice(
    name: String,
    chosen: String?,
    choices: ImmutableList<LoadComputer>,
    onChoose: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    var isOpen by remember { mutableStateOf(false) }
    val canChoose = choices.size > 1

    OverlayDropdown(
        isExpanded = isOpen && canChoose,
        onExpandedChange = { isExpanded -> isOpen = isExpanded },
        menuContent = {
            Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = DsTheme.space.space4)) {
                choices.forEach { computer ->
                    DsMenuItem(
                        text = computer.name,
                        icon = if (computer.macId == chosen) {
                            Lucide.Check
                        } else {
                            Lucide.Monitor
                        },
                        onClick = {
                            isOpen = false
                            onChoose(computer.macId)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        modifier = modifier,
        placement = OverlayPlacement.BottomStart,
        isWidthMatchingAnchor = false,
        isToggledByAnchor = false,
    ) {
        Row(
            modifier = if (canChoose) {
                Modifier.pressable(
                    onPress = { isOpen = !isOpen },
                    interactionSource = remember { MutableInteractionSource() },
                    role = Role.DropdownList,
                    label = stringResource(Res.string.load_choose, name),
                )
            } else {
                Modifier
            },
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsText(
                text = name,
                style = DsTheme.typography.caption,
                color = colors.content02,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (canChoose) {
                DsIcon(
                    icon = Lucide.ChevronDown,
                    contentDescription = null,
                    size = DsTheme.size.iconSm,
                    tint = colors.content02,
                )
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    LoadComputerChoice(
        name = "Quiet Heron",
        chosen = "heron",
        choices = persistentListOf(
            LoadComputer(macId = "heron", name = "Quiet Heron"),
            LoadComputer(macId = "otter", name = "Amber Otter"),
        ),
        onChoose = {},
    )
}
