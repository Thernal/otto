package io.thernal.otto.features.people.impl.presentation.view.answer.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import io.thernal.otto.features.people.impl.presentation.preview.PreviewRequest
import org.jetbrains.compose.resources.stringResource
import otto.features.people.impl.generated.resources.Res
import otto.features.people.impl.generated.resources.people_asks

/** Who asks, the command's words, and every value it was given, as they were sent. */
@Composable
internal fun RequestWords(
    request: PersonRequest,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val type = OtTheme.type
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OtSpace.s8)) {
        BasicText(
            text = stringResource(Res.string.people_asks, request.person),
            style = type.body.copy(color = colors.content05),
        )
        BasicText(text = request.words, style = type.read.copy(color = colors.content01))
        if (request.params.isNotEmpty()) {
            RequestParams(params = request.params, modifier = Modifier.padding(top = OtSpace.s2))
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    RequestWords(request = PreviewRequest)
}
