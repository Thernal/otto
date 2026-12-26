package io.thernal.otto.features.people.impl.presentation.view.join

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActionBar
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtField
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.people.impl.presentation.components.CentredPage
import io.thernal.otto.features.people.impl.presentation.components.CentredText
import io.thernal.otto.features.people.impl.presentation.components.CodeToCompare
import io.thernal.otto.features.people.impl.presentation.view.join.components.JoinComputer
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinIntent
import io.thernal.otto.features.people.impl.presentation.view.join.contract.JoinState
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_join
import otto.features.people.impl.generated.resources.people_join_ask
import otto.features.people.impl.generated.resources.people_join_done
import otto.features.people.impl.generated.resources.people_join_joining
import otto.features.people.impl.generated.resources.people_join_match
import otto.features.people.impl.generated.resources.people_join_name
import otto.features.people.impl.generated.resources.people_join_text
import otto.features.people.impl.generated.resources.people_join_title
import otto.features.people.impl.generated.resources.people_join_wait

@Composable
internal fun JoinContent(
    state: State<JoinState>,
    onIntent: (JoinIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val screen = state.value
    val joining = screen.joining
    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            OtAppBar(title = stringResource(Res.string.people_join), onBack = onBack)
            CentredPage {
                if (joining != null) {
                    CentredText(text = stringResource(Res.string.people_join_match, joining.computer))
                    CodeToCompare(number = joining.number)
                    CentredText(text = stringResource(Res.string.people_join_wait), isQuiet = true)
                } else {
                    CentredText(text = stringResource(Res.string.people_join_title))
                    CentredText(text = stringResource(Res.string.people_join_text), isQuiet = true)
                    OtField(
                        value = screen.name,
                        onValue = { text -> onIntent(JoinIntent.ChangeName(text = text)) },
                        placeholder = stringResource(Res.string.people_join_name),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (screen.computers.size > 1) {
                        JoinComputer(
                            computers = screen.computers,
                            macId = screen.macId,
                            onChoose = { macId -> onIntent(JoinIntent.Choose(macId = macId)) },
                        )
                    }
                }
            }
            OtActionBar(
                actions = listOf(
                    if (joining != null) {
                        OtAction(
                            label = stringResource(Res.string.people_join_done),
                            emphasis = OtEmphasis.Secondary,
                            onClick = onBack,
                        )
                    } else {
                        OtAction(
                            label = stringResource(
                                if (screen.isJoining) {
                                    Res.string.people_join_joining
                                } else {
                                    Res.string.people_join_ask
                                },
                            ),
                            emphasis = OtEmphasis.Primary,
                            onClick = { onIntent(JoinIntent.Join) },
                        )
                    },
                ),
                modifier = Modifier.background(OtTheme.colors.background01).navigationBarsPadding(),
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    JoinContent(state = rememberUpdatedState(JoinState()), onIntent = {}, onBack = {})
}
