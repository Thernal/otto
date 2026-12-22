package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.load_agree_choose
import otto.features.sessions.impl.generated.resources.load_gone_computer
import otto.features.sessions.impl.generated.resources.load_no_test_phone
import otto.features.sessions.impl.generated.resources.load_not_agreed
import otto.features.sessions.impl.generated.resources.load_not_agreed_caption
import otto.features.sessions.impl.generated.resources.load_repos_own
import otto.features.sessions.impl.generated.resources.load_repos_own_caption
import otto.features.sessions.impl.generated.resources.load_test_phone
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.FolderGit2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.agreement.DsAgreementKey
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.domain.placement.OverlayPlacement
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.OverlayDropdown
import io.thernal.otto.core.protocol.AGREEMENT_OWN
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAgreement
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAgreementChoice
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

/**
 * Where one agreement stands, as an outlined pill, and its menu: every computer (for phone tests with its test phone),
 * "The repo's own" for heavy builds, and Not agreed once something is.
 */
@Composable
internal fun LoadAgreementChoices(
    label: String,
    agreement: LoadAgreement,
    choices: ImmutableList<LoadAgreementChoice>,
    isOwnOffered: Boolean,
    onChoose: (String) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    val choose = { on: String ->
        isOpen = false
        onChoose(on)
    }
    val value = when (agreement.on) {
        null -> stringResource(Res.string.load_not_agreed)
        AGREEMENT_OWN -> stringResource(Res.string.load_repos_own)
        else -> agreement.computer ?: stringResource(Res.string.load_gone_computer)
    }

    OverlayDropdown(
        isExpanded = isOpen,
        onExpandedChange = { isExpanded -> isOpen = isExpanded },
        menuContent = {
            Column(modifier = Modifier.width(IntrinsicSize.Max).padding(vertical = DsTheme.space.space4)) {
                choices.forEach { computer ->
                    DsMenuItem(
                        text = computer.name,
                        icon = if (computer.macId == agreement.on) {
                            Lucide.Check
                        } else {
                            Lucide.Monitor
                        },
                        onClick = { choose(computer.macId) },
                        modifier = Modifier.fillMaxWidth(),
                        caption = when {
                            isOwnOffered -> null
                            computer.testPhone != null -> stringResource(Res.string.load_test_phone, computer.testPhone)
                            else -> stringResource(Res.string.load_no_test_phone)
                        },
                    )
                }
                if (isOwnOffered) {
                    DsMenuItem(
                        text = stringResource(Res.string.load_repos_own),
                        icon = if (agreement.on == AGREEMENT_OWN) {
                            Lucide.Check
                        } else {
                            Lucide.FolderGit2
                        },
                        onClick = { choose(AGREEMENT_OWN) },
                        modifier = Modifier.fillMaxWidth(),
                        caption = stringResource(Res.string.load_repos_own_caption),
                    )
                }
                if (agreement.on != null) {
                    DsMenuItem(
                        text = stringResource(Res.string.load_not_agreed),
                        icon = Lucide.X,
                        onClick = { choose("") },
                        modifier = Modifier.fillMaxWidth(),
                        caption = stringResource(Res.string.load_not_agreed_caption),
                    )
                }
            }
        },
        placement = OverlayPlacement.BottomEnd,
        isWidthMatchingAnchor = false,
        isToggledByAnchor = false,
    ) {
        DsAgreementKey(
            value = value,
            description = stringResource(Res.string.load_agree_choose, label, value),
            onClick = { isOpen = !isOpen },
            isAgreed = agreement.on != null,
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    LoadAgreementChoices(
        label = "Phone tests run on",
        agreement = LoadAgreement(topic = "phoneTests"),
        choices = persistentListOf(),
        isOwnOffered = false,
        onChoose = {},
    )
}
