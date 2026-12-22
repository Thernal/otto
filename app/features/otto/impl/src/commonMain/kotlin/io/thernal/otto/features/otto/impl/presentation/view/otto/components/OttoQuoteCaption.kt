package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.runtime.Composable
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_quote_event
import otto.features.otto.impl.generated.resources.otto_quote_other
import otto.features.otto.impl.generated.resources.otto_quote_otto
import otto.features.otto.impl.generated.resources.otto_quote_you
import otto.features.otto.impl.generated.resources.otto_replying_to
import otto.features.otto.impl.generated.resources.otto_worker_name
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoQuoteAuthor
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoQuoteItem
import org.jetbrains.compose.resources.stringResource

/** "Otto", or with [isReplying] "Replying to Otto". */
@Composable
internal fun OttoQuoteItem.caption(isReplying: Boolean): String {
    val name = stringResource(
        when (author) {
            OttoQuoteAuthor.You -> Res.string.otto_quote_you
            OttoQuoteAuthor.Otto -> Res.string.otto_quote_otto
            OttoQuoteAuthor.Worker -> Res.string.otto_worker_name
            OttoQuoteAuthor.Event -> Res.string.otto_quote_event
            OttoQuoteAuthor.Other -> Res.string.otto_quote_other
        },
    )
    return if (isReplying) {
        stringResource(Res.string.otto_replying_to, name)
    } else {
        name
    }
}
