package io.thernal.otto.features.asks.api.domain.model

/** One of Claude's questions: answered with an option's label, several labels when [isMultiSelect], or own words. */
data class AskQuestion(
    val question: String,
    val header: String?,
    val options: List<AskQuestionOption>,
    val isMultiSelect: Boolean,
)
