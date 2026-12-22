package io.thernal.otto.core.designsystem.components.quote.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider

internal class DsQuotePreviewProvider : PreviewParameterProvider<DsQuotePreview> {
    override val values: Sequence<DsQuotePreview> = sequenceOf(
        DsQuotePreview(
            caption = "Replying to Otto · Shopfront regress test",
            text = "The sign-out button does nothing on the profile screen",
            huePlace = 0,
        ),
        DsQuotePreview(caption = "Replying to You", text = "Bu gün nə var?"),
        DsQuotePreview(
            caption = "Otto · Shopfront regress test",
            text =
            "The sign-out button does nothing on the profile screen, and the back key leaves the app instead of " +
                "the screen it came from, which was not so before the last release candidate.",
            huePlace = 0,
            maxLines = 3,
            isInBubble = true,
        ),
    )
}
