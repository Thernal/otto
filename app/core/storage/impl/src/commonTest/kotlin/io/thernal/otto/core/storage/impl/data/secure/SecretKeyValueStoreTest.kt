package io.thernal.otto.core.storage.impl.data.secure

import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.testing.KeyValueStoreContract

class SecretKeyValueStoreTest : KeyValueStoreContract() {
    override fun createStore(): KeyValueStore {
        return SecretKeyValueStore(InMemorySecretBackend())
    }
}
