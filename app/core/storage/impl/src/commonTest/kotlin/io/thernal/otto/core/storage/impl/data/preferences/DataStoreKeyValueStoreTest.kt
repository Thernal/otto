package io.thernal.otto.core.storage.impl.data.preferences

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.testing.KeyValueStoreContract

class DataStoreKeyValueStoreTest : KeyValueStoreContract() {
    private val directory = temporaryDirectory()

    override fun createStore(): KeyValueStore {
        val file = StorageDirectory(directory.toString()).file("test.preferences_pb")
        return DataStoreKeyValueStore(preferencesDataStore(file))
    }

    override fun disposeStore() {
        directory.deleteRecursively()
    }
}
