package io.thernal.otto.core.platform.api.data

/**
 * What a launcher hands the application graph at creation, and the only way platform state enters
 * it: a capability that needs the platform declares it as a constructor parameter instead of reaching
 * for a global. Android carries the application `Context`; iOS carries nothing yet.
 */
expect class PlatformContext
