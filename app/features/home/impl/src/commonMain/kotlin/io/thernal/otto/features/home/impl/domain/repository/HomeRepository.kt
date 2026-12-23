package io.thernal.otto.features.home.impl.domain.repository

import kotlinx.coroutines.flow.Flow

/** What the owner chose on the home's places, kept on this phone. */
interface HomeRepository {
    /** The computers whose projects are shown. */
    fun unfolded(): Flow<Set<String>>

    /** Shows what [key] holds, or folds it away again. */
    suspend fun toggleFold(key: String)
}
