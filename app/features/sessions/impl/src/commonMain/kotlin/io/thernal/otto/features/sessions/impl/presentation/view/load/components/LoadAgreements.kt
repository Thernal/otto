package io.thernal.otto.features.sessions.impl.presentation.view.load.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.load_agree_failed
import otto.features.sessions.impl.generated.resources.load_agreed
import otto.features.sessions.impl.generated.resources.load_heavy_builds
import otto.features.sessions.impl.generated.resources.load_phone_tests
import io.thernal.otto.core.designsystem.components.agreement.DsAgreementRow
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.protocol.AGREEMENT_HEAVY_BUILDS
import io.thernal.otto.core.protocol.AGREEMENT_OWN
import io.thernal.otto.core.protocol.AGREEMENT_PHONE_TESTS
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAgreement
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadAgreementChoice
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

/**
 * "Agreed between managers", at the top of Load: the computer phone tests run on, and where heavy builds run — a
 * computer or each repo's own. A choice is sent as `agreementSet`; every manager reads it before it picks a computer.
 */
@Composable
internal fun LoadAgreements(
    agreements: ImmutableList<LoadAgreement>,
    choices: ImmutableList<LoadAgreementChoice>,
    problem: String?,
    onAgree: (topic: String, on: String) -> Unit,
) {
    val space = DsTheme.space

    LoadSectionHead(title = stringResource(Res.string.load_agreed))
    Column(
        modifier = Modifier.padding(horizontal = space.gutter, vertical = space.space4),
        verticalArrangement = Arrangement.spacedBy(space.space12),
    ) {
        agreements.forEach { agreement ->
            val label = stringResource(
                if (agreement.topic == AGREEMENT_HEAVY_BUILDS) {
                    Res.string.load_heavy_builds
                } else {
                    Res.string.load_phone_tests
                },
            )
            DsAgreementRow(label = label) {
                LoadAgreementChoices(
                    label = label,
                    agreement = agreement,
                    choices = choices,
                    isOwnOffered = agreement.topic == AGREEMENT_HEAVY_BUILDS,
                    onChoose = { on -> onAgree(agreement.topic, on) },
                )
            }
        }
        problem?.let { reason ->
            DsText(
                text = stringResource(Res.string.load_agree_failed, reason),
                style = DsTheme.typography.caption,
                color = DsTheme.colors.danger,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    Column {
        LoadAgreements(
            agreements = persistentListOf(
                LoadAgreement(topic = AGREEMENT_PHONE_TESTS, on = "m2", computer = "Amber Otter"),
                LoadAgreement(topic = AGREEMENT_HEAVY_BUILDS, on = AGREEMENT_OWN),
            ),
            choices = persistentListOf(LoadAgreementChoice(macId = "m2", name = "Amber Otter", testPhone = "Pixel 7a")),
            problem = null,
            onAgree = { _, _ -> },
        )
    }
}
