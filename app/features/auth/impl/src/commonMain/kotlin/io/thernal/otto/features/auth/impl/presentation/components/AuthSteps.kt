package io.thernal.otto.features.auth.impl.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_step_notify
import otto.features.auth.impl.generated.resources.auth_step_pair
import otto.features.auth.impl.generated.resources.auth_step_sign_in
import otto.features.auth.impl.generated.resources.auth_steps_description
import io.thernal.otto.core.designsystem.components.steps.DsSteps
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

/** The first run's steps — sign in, pair, notify — at [current] (1-based). */
@Composable
internal fun AuthSteps(
    current: Int,
    modifier: Modifier = Modifier,
) {
    DsSteps(
        steps = persistentListOf(
            stringResource(Res.string.auth_step_sign_in),
            stringResource(Res.string.auth_step_pair),
            stringResource(Res.string.auth_step_notify),
        ),
        current = current,
        description = stringResource(Res.string.auth_steps_description),
        modifier = modifier,
    )
}
