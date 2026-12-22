package io.thernal.otto.detektrules

import dev.detekt.api.RuleSet
import dev.detekt.api.RuleSetId
import dev.detekt.api.RuleSetProvider
import io.thernal.otto.detektrules.collections.UnsafeCollectionIndexAccess
import io.thernal.otto.detektrules.packageboundary.LayerPackageBoundary
import io.thernal.otto.detektrules.packageboundary.LayerPackageRequired
import io.thernal.otto.detektrules.preview.PreviewMustBePrivate
import io.thernal.otto.detektrules.style.ExpressionBodyNotAllowed
import io.thernal.otto.detektrules.style.MultilineConstructorRequired

class ProjectRuleSetProvider : RuleSetProvider {
    override val ruleSetId = RuleSetId("project")

    override fun instance() = RuleSet(
        ruleSetId,
        listOf(
            ::PreviewMustBePrivate,
            ::UnsafeCollectionIndexAccess,
            ::LayerPackageBoundary,
            ::LayerPackageRequired,
            ::ExpressionBodyNotAllowed,
            ::MultilineConstructorRequired,
        ),
    )
}
