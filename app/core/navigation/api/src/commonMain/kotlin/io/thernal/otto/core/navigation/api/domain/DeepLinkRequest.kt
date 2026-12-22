package io.thernal.otto.core.navigation.api.domain

data class DeepLinkRequest(
    val deepLink: DeepLink,
    val source: DeepLinkSource,
)
