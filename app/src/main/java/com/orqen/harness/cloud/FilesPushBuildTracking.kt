package com.orqen.harness.cloud

/** Passive handoff from a Files push. Never pushes or dispatches a workflow itself. */
internal object FilesPushBuildTracking {
    fun repository(
        projectId: String,
        stored: ProjectRepository?,
        destination: FilesPushDestination,
        localSha: String,
        remote: GitHubRepositoryInfo,
        remoteSha: String?,
    ): ProjectRepository? {
        if (!remote.fullName.equals(destination.repository, true) || remote.defaultBranch != destination.branch ||
            !CloudArtifactProof.exactCommit(localSha, remoteSha)) return null
        // Do not remap a project to a different repository just because a push URL exists.
        if (stored != null && (stored.projectId != projectId || !stored.fullName.equals(remote.fullName, true))) return null
        val existing = stored ?: ProjectRepository(projectId, remote.fullName, remote.htmlUrl, remote.cloneUrl)
        return existing.copy(defaultBranch = remote.defaultBranch, private = remote.private, lastPushedSha = localSha)
    }

    fun sameBuild(expected: ProjectRepository, current: ProjectRepository?): Boolean =
        current != null && expected.projectId == current.projectId &&
            expected.fullName.equals(current.fullName, true) &&
            expected.defaultBranch == current.defaultBranch &&
            expected.workflowFile == current.workflowFile &&
            CloudArtifactProof.exactCommit(expected.lastPushedSha, current.lastPushedSha)

    fun begin(repository: ProjectRepository, previous: CloudBuildRecord?, now: Long = System.currentTimeMillis()): CloudBuildRecord {
        if (previous != null && previous.projectId == repository.projectId && previous.filesPushObserved &&
            previous.repositoryFullName.equals(repository.fullName, true) && previous.branch == repository.defaultBranch &&
            CloudArtifactProof.exactCommit(previous.headSha, repository.lastPushedSha)) return previous
        return CloudBuildRecord(
            projectId = repository.projectId,
            status = CloudBuildStatus.WAITING_FOR_ACTIONS,
            messageKey = CloudMessageKey.WAITING_FOR_ACTIONS,
            repositoryFullName = repository.fullName,
            branch = repository.defaultBranch,
            headSha = repository.lastPushedSha,
            startedAtMillis = now,
            updatedAtMillis = now,
            filesPushObserved = true,
        )
    }
}
