package io.thernal.otto.core.platform.wiring

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import io.thernal.otto.core.platform.api.data.PlatformContext

/** The application `Context`, for the kits whose Android wiring asks the graph for it (storage-kit). */
@BindingContainer
@ContributesTo(AppScope::class)
interface PlatformAndroidBindingModule {
    companion object {
        @Provides
        fun provideApplicationContext(platformContext: PlatformContext): Context {
            return platformContext.context
        }
    }
}
