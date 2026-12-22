package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.choices.DsChoice

/** The raised [option]'s choices, in the order of its values. */
internal fun DeskNewAgent.toChoices(option: DeskNewOption): List<DsChoice> = choiceValues(option).map { value ->
    when (option) {
        DeskNewOption.Computer -> computers.first { it.id == value }.let {
            DsChoice(text = it.name, detail = if (it.isOnline) "Online" else "Offline")
        }
        DeskNewOption.Repo -> offered.first { it.path == value }.let {
            DsChoice(text = it.name, detail = if (it.isPresent == false) "Cloned first into $value" else value)
        }
        DeskNewOption.Model, DeskNewOption.Account -> DsChoice(text = value)
        DeskNewOption.Permission -> DeskPermissionMode.valueOf(value).let {
            DsChoice(text = it.title, detail = it.detail)
        }
        DeskNewOption.Branch -> when (DeskPlace.valueOf(value)) {
            DeskPlace.Auto -> DsChoice(
                text = "Automatic",
                detail = "The checkout for the repo's first agent, a worktree for later ones",
            )
            DeskPlace.Checkout -> DsChoice(text = "Checkout")
            DeskPlace.Worktree -> DsChoice(text = "Own worktree", detail = "On a branch of its own")
        }
    }
}
