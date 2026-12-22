package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.FolderGit2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.agreement.DsAgreementKey
import io.thernal.otto.core.designsystem.components.agreement.DsAgreementRow
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.menu.DsMenuItem
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.protocol.AGREEMENT_HEAVY_BUILDS
import io.thernal.otto.core.protocol.AGREEMENT_OWN
import io.thernal.otto.core.protocol.AGREEMENT_PHONE_TESTS
import io.thernal.otto.desktop.Outcome
import kotlinx.coroutines.launch

/**
 * "Agreed between managers", at the top of Load: the computer phone tests run on, and where heavy builds run — a
 * computer or each repo's own. A choice is sent as `agreementSet`; every manager reads it before it picks a computer.
 */
@Composable
internal fun DeskLoadAgreements(
    agreements: DeskAgreements,
    onAgree: suspend (topic: String, on: String) -> Outcome,
) {
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<String?>(null) }
    val agree = { topic: String, on: String ->
        scope.launch {
            problem = (onAgree(topic, on) as? Outcome.Failed)?.let { "Not agreed — ${it.reason}" }
        }
        Unit
    }
    DsSectionHeader(title = "Agreed between managers")
    AgreementRow(
        label = "Phone tests run on",
        agreement = agreements.phoneTests,
        computers = agreements.computers,
        isOwnOffered = false,
        onChoose = { agree(AGREEMENT_PHONE_TESTS, it) },
    )
    AgreementRow(
        label = "Heavy builds run on",
        agreement = agreements.heavyBuilds,
        computers = agreements.computers,
        isOwnOffered = true,
        onChoose = { agree(AGREEMENT_HEAVY_BUILDS, it) },
    )
    problem?.let { DsText(text = it, style = DsTheme.typography.caption, color = DsTheme.colors.danger) }
}

/** One agreement and its menu: the computers (their test phones said), "The repo's own" for builds, and Not agreed. */
@Composable
private fun AgreementRow(
    label: String,
    agreement: DeskAgreement,
    computers: List<DeskAgreementChoice>,
    isOwnOffered: Boolean,
    onChoose: (String) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    val choose = { on: String ->
        isOpen = false
        onChoose(on)
    }
    DsAgreementRow(label = label) {
        Box {
            DsAgreementKey(
                value = agreement.name,
                description = "$label ${agreement.name} — choose",
                onClick = { isOpen = !isOpen },
                density = DsDensity.Desk,
                isAgreed = agreement.on != null,
            )
            DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
                computers.forEach { computer ->
                    DsMenuItem(
                        text = computer.name,
                        icon = if (computer.id == agreement.on) Lucide.Check else Lucide.Monitor,
                        onClick = { choose(computer.id) },
                        modifier = Modifier.fillMaxWidth(),
                        caption = computer.caption.takeUnless { isOwnOffered },
                    )
                }
                if (isOwnOffered) {
                    DsMenuItem(
                        text = REPOS_OWN,
                        icon = if (agreement.on == AGREEMENT_OWN) Lucide.Check else Lucide.FolderGit2,
                        onClick = { choose(AGREEMENT_OWN) },
                        modifier = Modifier.fillMaxWidth(),
                        caption = "Where each repo's agents run",
                    )
                }
                if (agreement.on != null) {
                    DsMenuItem(
                        text = "Not agreed",
                        icon = Lucide.X,
                        onClick = { choose("") },
                        modifier = Modifier.fillMaxWidth(),
                        caption = "Each manager asks you",
                    )
                }
            }
        }
    }
}
