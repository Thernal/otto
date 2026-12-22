package io.thernal.otto.core.presentation.api.form.validator

import io.thernal.otto.core.presentation.api.string.UiString

/** The message for an invalid value, or null for a valid one. */
fun interface FieldValidator<V> {
    fun validate(value: V): UiString?
}
