package io.thernal.otto.features.auth.impl.presentation.view.signin.components

import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_google_logo
import otto.features.auth.impl.generated.resources.auth_sign_in_google
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.large
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Off while a sign-in runs, so a second tap does not open a second sheet. */
@Immutable
internal data class SignInButtonState(
    val isEnabled: Boolean,
)

@Composable
internal fun SignInButton(
    state: State<SignInButtonState>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DsButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        emphasis = DsButtonEmphasis.secondary,
        size = DsButtonSize.large,
        enabled = state.value.isEnabled,
    ) {
        Image(
            painter = painterResource(Res.drawable.auth_google_logo),
            contentDescription = null,
            modifier = Modifier.size(DsTheme.size.iconMd),
        )
        DsText(text = stringResource(Res.string.auth_sign_in_google))
    }
}

@DsPreview
@Composable
private fun Preview() {
    SignInButton(state = rememberUpdatedState(SignInButtonState(isEnabled = true)), onClick = {})
}
