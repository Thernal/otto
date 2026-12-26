package io.thernal.otto.features.people.impl.presentation.view.person.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActionBar
import io.thernal.otto.core.designsystem.components.ot.OtAppBar
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.features.people.api.domain.model.Person
import io.thernal.otto.features.people.impl.presentation.components.CentredPage
import io.thernal.otto.features.people.impl.presentation.components.CentredText
import io.thernal.otto.features.people.impl.presentation.components.CodeToCompare
import io.thernal.otto.features.people.impl.presentation.view.person.contract.PersonIntent
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_add
import otto.features.people.impl.generated.resources.people_match_same
import otto.features.people.impl.generated.resources.people_match_text
import otto.features.people.impl.generated.resources.people_match_title
import otto.features.people.impl.generated.resources.people_no

/** Somebody took the invitation: the owner compares the number with their screen before they are in. */
@Composable
internal fun ColumnScope.PersonMatch(
    person: Person,
    isSending: Boolean,
    onIntent: (PersonIntent) -> Unit,
    onBack: () -> Unit,
) {
    OtAppBar(title = stringResource(Res.string.people_add), onBack = onBack)
    CentredPage {
        CentredText(text = stringResource(Res.string.people_match_title, person.name))
        CodeToCompare(number = person.number.orEmpty())
        CentredText(text = stringResource(Res.string.people_match_text), isQuiet = true)
    }
    OtActionBar(
        actions = listOf(
            OtAction(
                label = stringResource(Res.string.people_match_same),
                emphasis = OtEmphasis.Primary,
                onClick = {
                    if (!isSending) {
                        onIntent(PersonIntent.SameCode)
                    }
                },
            ),
            OtAction(
                label = stringResource(Res.string.people_no),
                emphasis = OtEmphasis.Secondary,
                onClick = {
                    if (!isSending) {
                        onIntent(PersonIntent.OtherCode)
                    }
                },
            ),
        ),
        modifier = Modifier.background(OtTheme.colors.background01).navigationBarsPadding(),
    )
}
