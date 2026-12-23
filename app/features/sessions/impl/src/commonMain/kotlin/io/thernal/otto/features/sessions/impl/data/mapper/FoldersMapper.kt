package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.FoldersListDto
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolder
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolders

internal fun FoldersListDto.toAgentFolders(): AgentFolders {
    return AgentFolders(
        path = path,
        parent = parent,
        folders = folders.map { folder -> AgentFolder(name = folder.name, isRepo = folder.isRepo == true) },
        isCut = isCut == true,
    )
}
