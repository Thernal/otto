package io.thernal.otto.features.auth.impl.presentation.view.notify

import io.thernal.otto.features.auth.impl.presentation.components.AuthPicture
import io.thernal.otto.features.auth.impl.presentation.components.AuthSteps
import io.thernal.otto.features.auth.impl.presentation.view.notify.components.NotifyButtons
import io.thernal.otto.features.auth.impl.presentation.view.notify.contract.NotifyIntent
import otto.features.auth.impl.generated.resources.Res
import otto.features.auth.impl.generated.resources.auth_notify_lede
import otto.features.auth.impl.generated.resources.auth_notify_picture
import otto.features.auth.impl.generated.resources.auth_notify_title
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.components.appbar.DsAppBar
import io.thernal.otto.core.designsystem.components.page.DsPage
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NotifyContent(
    onIntent: (NotifyIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val space = DsTheme.space
    val typography = DsTheme.typography

    DsPage(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DsAppBar {
                AuthSteps(current = NOTIFY_STEP, modifier = Modifier.weight(1f))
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
                        DsText(
                            text = stringResource(Res.string.auth_notify_title),
                            style = typography.display,
                        )
                        DsText(
                            text = stringResource(Res.string.auth_notify_lede),
                            style = typography.bodyLg,
                            color = DsTheme.colors.content02,
                        )
                        AuthPicture(
                            description = stringResource(Res.string.auth_notify_picture),
                            backLeftAccount = PICTURE_BACK_LEFT_ACCOUNT,
                        )
                    }
                    NotifyButtons(
                        onAnswer = { onIntent(NotifyIntent.Answer) },
                        modifier = Modifier.padding(top = space.space20),
                    )
                }
            }
        }
    }
}

private const val NOTIFY_STEP = 3
private const val PICTURE_BACK_LEFT_ACCOUNT = 4

@DsPreview
@Composable
private fun Preview() {
    NotifyContent(onIntent = {})
}
