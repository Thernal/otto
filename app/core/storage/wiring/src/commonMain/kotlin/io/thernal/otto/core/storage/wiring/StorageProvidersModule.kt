package io.thernal.otto.core.storage.wiring

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.SoundPreferences
import io.thernal.otto.core.storage.api.data.ThemePreferences
import io.thernal.otto.core.storage.impl.data.preferences.KeyValueSoundPreferences
import io.thernal.otto.core.storage.impl.data.preferences.KeyValueThemePreferences
import io.thernal.otto.core.storage.impl.data.preferences.StorageDirectory
import io.thernal.otto.core.storage.impl.data.preferences.preferencesKeyValueStore

/**
 * Binds the plain store into an application graph. The directory and the secure store are
 * platform bindings — `StorageAndroidProvidersModule` (which needs an Android `Context` in the graph) and
 * `StorageIosProvidersModule`. On the desktop the app's graph provides the directory itself
 * (`jvmStorageDirectory("<app>")`: a JVM has no bundle to name it), and there is no secure store yet.
 * Every binding is a singleton: DataStore allows one instance per file.
 */
@BindingContainer
@ContributesTo(AppScope::class)
interface StorageProvidersModule {
    companion object {
        @Provides
        @SingleIn(AppScope::class)
        fun provideKeyValueStore(directory: StorageDirectory): KeyValueStore {
            return preferencesKeyValueStore(directory)
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideThemePreferences(store: KeyValueStore): ThemePreferences {
            return KeyValueThemePreferences(store)
        }

        @Provides
        @SingleIn(AppScope::class)
        fun provideSoundPreferences(store: KeyValueStore): SoundPreferences {
            return KeyValueSoundPreferences(store)
        }
    }
}
