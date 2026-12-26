package io.thernal.otto.features.settings.impl.presentation.view.settings.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import io.thernal.otto.core.designsystem.components.ot.OtGroup
import io.thernal.otto.core.designsystem.components.ot.OtGroupRow
import io.thernal.otto.core.designsystem.components.ot.OtPersonMark
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.PersonItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_add_person
import otto.features.settings.impl.generated.resources.settings_people
import otto.features.settings.impl.generated.resources.settings_person_always
import otto.features.settings.impl.generated.resources.settings_person_asks

/** The people whose agents may ask the owner's computers for work; under them, another is invited. */
@Composable
internal fun PeopleSection(
    people: ImmutableList<PersonItem>,
    onPerson: (personId: String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OtGroup(title = stringResource(Res.string.settings_people), modifier = modifier) {
        people.forEachIndexed { index, person ->
            OtGroupRow(
                title = person.name,
                icon = null,
                onClick = { onPerson(person.id) },
                mark = { OtPersonMark(name = person.name) },
                line = when {
                    !person.isIn -> stringResource(Res.string.settings_person_asks)

                    person.always > 0 -> pluralStringResource(
                        Res.plurals.settings_person_always,
                        person.always,
                        person.always,
                    )

                    else -> null
                },
                isFirst = index == 0,
                isOpening = true,
            )
        }
        OtGroupRow(
            title = stringResource(Res.string.settings_add_person),
            icon = Lucide.Plus,
            onClick = onAdd,
            isFirst = people.isEmpty(),
            isOpening = true,
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    PeopleSection(
        people = persistentListOf(PersonItem(id = "person-1", name = "Mira", isIn = true, always = 2)),
        onPerson = {},
        onAdd = {},
    )
}
