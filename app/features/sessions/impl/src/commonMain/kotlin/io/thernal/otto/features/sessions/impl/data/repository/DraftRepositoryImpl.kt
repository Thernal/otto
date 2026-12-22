package io.thernal.otto.features.sessions.impl.data.repository

import io.thernal.otto.features.sessions.impl.domain.repository.DraftRepository

/** In memory: a draft outlives its screen, not the app. */
class DraftRepositoryImpl : DraftRepository {
    private val drafts = mutableMapOf<String, String>()

    override fun draft(key: String): String {
        return drafts[key].orEmpty()
    }

    override fun setDraft(
        key: String,
        text: String,
    ) {
        if (text.isEmpty()) {
            drafts.remove(key)
        } else {
            drafts[key] = text
        }
    }
}
