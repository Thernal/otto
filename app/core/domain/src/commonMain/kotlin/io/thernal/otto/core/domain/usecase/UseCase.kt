@file:MustUseReturnValues

package io.thernal.otto.core.domain.usecase

/** Synchronous, no failure modelling: a pure computation. */
interface UseCase<Input, Output> {
    operator fun invoke(params: Input): Output
}
