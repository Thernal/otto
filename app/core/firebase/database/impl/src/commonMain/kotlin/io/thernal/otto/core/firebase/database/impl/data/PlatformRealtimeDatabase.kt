package io.thernal.otto.core.firebase.database.impl.data

import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase

/** The database for the platform this is compiled for; `wiring` binds it. */
expect fun platformRealtimeDatabase(): RealtimeDatabase
