package io.thernal.otto.features.auth.impl.presentation.view.signin

import io.thernal.otto.features.auth.impl.presentation.components.AuthPicture
import io.thernal.otto.features.auth.impl.presentation.components.AuthSteps
import io.thernal.otto.features.auth.impl.presentation.view.signin.components.SignInButton
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInIntent
import io.thernal.otto.features.auth.impl.presentation.view.signin.contract.SignInState
import io.thernal.otto.features.auth.impl.presentation.view.signin.mapper.toSignInButtonState
import io.thernal.otto.features.auth.impl.presentation.view.signin.preview.SignInStatePreviewProvider
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_sign_in_fine
import otto.features.auth.impl.generated.resources.auth_sign_in_lede
import otto.features.auth.impl.generated.resources.auth_sign_in_name
import otto.features.auth.impl.generated.resources.auth_sign_in_picture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

/** The first page a new phone sees: what Otto is, and Google sign-in held to the bottom. */
@Composable
internal fun SignInContent(
    state: State<SignInState>,
    onIntent: (SignInIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space
    val typography = DsTheme.typography
    val colors = DsTheme.colors

    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DsAppBar {
                AuthSteps(current = SIGN_IN_STEP, modifier = Modifier.weight(1f))
            }
            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .navigationBarsPadding()
                        .padding(start = space.gutter, end = space.gutter, top = space.space12, bottom = space.space20),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(space.space20)) {
                        AuthPicture(
                            description = stringResource(Res.string.auth_sign_in_picture),
                            backLeftAccount = PICTURE_BACK_LEFT_ACCOUNT,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(space.space12)) {
                            DsText(
                                text = stringResource(Res.string.auth_sign_in_name),
                                style = typography.poster,
                                maxLines = 1,
                                autoSize = TextAutoSize.StepBased(maxFontSize = typography.poster.fontSize),
                            )
                            DsText(
                                text = stringResource(Res.string.auth_sign_in_lede),
                                style = typography.bodyLg,
                                color = colors.content02,
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.padding(top = space.space20),
                        verticalArrangement = Arrangement.spacedBy(space.space12),
                    ) {
                        SignInButton(
                            state = state.toSignInButtonState(),
                            onClick = { onIntent(SignInIntent.ContinueWithGoogle) },
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(
                                space = space.space6,
                                alignment = Alignment.CenterHorizontally,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DsIcon(
                                icon = Lucide.Lock,
                                contentDescription = null,
                                size = DsTheme.size.iconSm,
                                tint = colors.content03,
                            )
                            DsText(
                                text = stringResource(Res.string.auth_sign_in_fine),
                                style = typography.caption,
                                color = colors.content03,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val SIGN_IN_STEP = 1
private const val PICTURE_BACK_LEFT_ACCOUNT = 3

@DsPreview
@Composable
private fun Preview(@PreviewParameter(SignInStatePreviewProvider::class) state: SignInState) {
    SignInContent(state = rememberUpdatedState(state), onIntent = {})
}
