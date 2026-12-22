package io.thernal.otto.core.storage.testing

import io.thernal.otto.core.storage.api.data.KeyValueStore

class FakeKeyValueStoreTest : KeyValueStoreContract() {
    override fun createStore(): KeyValueStore {
        return FakeKeyValueStore()
    }
}
