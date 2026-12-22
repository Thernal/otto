package io.thernal.otto.core.navigation.api.domain

data class IncomingDeepLink(
    val uri: String,
    val source: DeepLinkSource,
)
