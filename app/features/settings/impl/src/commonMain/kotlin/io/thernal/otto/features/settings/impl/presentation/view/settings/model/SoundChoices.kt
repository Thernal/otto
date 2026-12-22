package io.thernal.otto.features.settings.impl.presentation.view.settings.model

/** The languages dictation and writing down offer, as BCP 47 tags; the first is the default. */
internal val Languages: List<String> = listOf("az-AZ", "en-US", "tr-TR", "ru-RU")

/** The voices that read aloud: empty is the computer's own, the others Azure's `az-AZ` voices. */
internal val Voices: List<String> = listOf("", "az-AZ-BabekNeural", "az-AZ-BanuNeural")
