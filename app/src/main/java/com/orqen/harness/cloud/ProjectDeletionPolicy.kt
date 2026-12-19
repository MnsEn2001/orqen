package com.orqen.harness.cloud

enum class ProjectDeletionAccess { CHECKING, NEEDS_SCOPE, NO_ADMIN, LINK_CHANGED, UNVERIFIED, READY }

/** App-side guards for the explicit two-field confirmation and optional remote. */
object ProjectDeletionPolicy {
    fun isBusy(deletionInProgress: Boolean, projectIsOpen: Boolean, targetHasLiveWork: Boolean): Boolean =
        deletionInProgress || projectIsOpen || targetHasLiveWork

    fun settledRun(task: String?, session: String?, outcomeTask: String?, outcomeSession: String?): Boolean =
        !task.isNullOrBlank() && task == outcomeTask && (session == null || session == outcomeSession)

    fun confirms(actualName: String, enteredName: String, enteredKeyword: String): Boolean =
        actualName.isNotBlank() && enteredName == actualName && enteredKeyword == "delete"

    // Confirmation is ordinary typed input, not a shortcut or pasted word.
    fun acceptKeywordEdit(before: String, after: String): Boolean =
        after.length <= "delete".length && after.all { it in 'a'..'z' } &&
            (after.length <= before.length && (0..after.length).any {
                before.removeRange(it, it + before.length - after.length) == after
            } ||
                after.indices.any { after.removeRange(it, it + 1) == before })

    fun githubAccess(
        confirmedRepository: String,
        authorization: GitHubAuthorization,
        repository: GitHubRepositoryInfo?,
    ): ProjectDeletionAccess = when {
        authorization.deletionScope == GitHubDeletionScope.MISSING -> ProjectDeletionAccess.NEEDS_SCOPE
        authorization.deletionScope != GitHubDeletionScope.GRANTED -> ProjectDeletionAccess.UNVERIFIED
        repository == null || !repository.fullName.equals(confirmedRepository, ignoreCase = true) || !repository.canAdmin ->
            ProjectDeletionAccess.NO_ADMIN
        else -> ProjectDeletionAccess.READY
    }

    /**
     * A valid local origin is required to prove what this workspace is linked to.
     * If a persisted repository binding exists, it must independently agree.
     */
    fun linkedRepository(origin: String?, stored: ProjectRepository?, projectId: String): String? {
        val remote = GitHubRemote.fullName(origin) ?: return null
        if (stored == null) return remote
        if (stored.projectId != projectId ||
            !stored.fullName.equals(remote, ignoreCase = true) ||
            !GitHubRemote.fullName(stored.cloneUrl).equals(remote, ignoreCase = true)
        ) return null
        return remote
    }
}
