package io.thernal.otto.features.asks.api.domain.model

/** An open ask of a Mac's session, of the Otto task [taskId] when the Mac says so: [options] are a permission's or a choice's, [questions] a question's. */
data class Ask(
    val id: String,
    val kind: AskKind,
    val macId: String,
    val mac: String,
    val sessionId: String,
    val accountId: String,
    val alias: String,
    val project: String,
    val taskId: String?,
    val title: String,
    val text: String,
    val options: List<AskOption>,
    val questions: List<AskQuestion>,
    val createdAt: Long,
    val expiresAt: Long,
)
