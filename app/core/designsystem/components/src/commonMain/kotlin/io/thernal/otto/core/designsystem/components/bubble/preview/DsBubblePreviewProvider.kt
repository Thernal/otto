package io.thernal.otto.core.designsystem.components.bubble.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider

internal class DsBubblePreviewProvider : PreviewParameterProvider<DsBubblePreview> {
    override val values: Sequence<DsBubblePreview> = sequenceOf(
        DsBubblePreview(
            text = "Spares worker: the admin panel still calls `/v1/orders`.",
            time = "09:50",
            task = "Spares",
            huePlace = 2,
            isMarkdown = true,
        ),
        DsBubblePreview(text = "Hansı ekranlar hələ v1-dədir?", time = "09:51", isOwner = true),
        DsBubblePreview(
            text = "Yalnız sifarişlər siyahısı. Bir buraxılış da v1-də saxlayaq?",
            time = "09:52",
            task = "Spares",
            huePlace = 2,
            dismiss = "No",
            go = "Yes",
        ),
        DsBubblePreview(text = "Inbox işi növbədədir; Shopfront bitəndə başlayacaq.", time = "09:55"),
        DsBubblePreview(
            text = "Shopfront regress testi 140 yoxlamadan 61-dədir; build-i quraşdırmaq üçün icazənizi gözləyir. " +
                "Spares işçisi v1 haqqında yenidən soruşur, onun üçün də bir cavab lazımdır.",
            time = "10:02",
            isOwner = true,
            task = "Shopfront — release candidate 2.4.0-rc.3 for the internal track",
            huePlace = 0,
        ),
    )
}
