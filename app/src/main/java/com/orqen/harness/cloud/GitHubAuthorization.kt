package com.orqen.harness.cloud

enum class GitHubWorkflowAccess { UNKNOWN, MISSING, GRANTED }

enum class GitHubDeletionScope { UNKNOWN, MISSING, GRANTED }

data class GitHubAuthorization(
    val login: String,
    val workflowAccess: GitHubWorkflowAccess,
    val deletionScope: GitHubDeletionScope = GitHubDeletionScope.UNKNOWN,
)

object GitHubAuthorizationPolicy {
    // Normal project actions use the selected account. Destructive scopes are never
    // granted as a side effect of connecting GitHub for project work.
    private const val PROJECT_SCOPES = "repo,workflow"

    fun cliArguments(refresh: Boolean, allowRepositoryDeletion: Boolean = false): List<String> =
        listOf("auth", if (refresh) "refresh" else "login", "--hostname", "github.com") +
            (if (refresh) emptyList() else listOf("--git-protocol", "https", "--web")) +
            listOf("--scopes", if (allowRepositoryDeletion) "$PROJECT_SCOPES,delete_repo" else PROJECT_SCOPES, "--insecure-storage")

    fun workflowAccess(oauthScopes: String?): GitHubWorkflowAccess {
        // Fine-grained tokens may not advertise any OAuth scopes. An absent or
        // empty header is not proof they lack access to a particular repository.
        val scopes = parseScopes(oauthScopes)
        return when {
            scopes.isEmpty() -> GitHubWorkflowAccess.UNKNOWN
            "repo" in scopes && "workflow" in scopes -> GitHubWorkflowAccess.GRANTED
            else -> GitHubWorkflowAccess.MISSING
        }
    }

    fun deletionScope(oauthScopes: String?): GitHubDeletionScope {
        val scopes = parseScopes(oauthScopes)
        return when {
            scopes.isEmpty() -> GitHubDeletionScope.UNKNOWN
            "delete_repo" in scopes -> GitHubDeletionScope.GRANTED
            else -> GitHubDeletionScope.MISSING
        }
    }

    private fun parseScopes(header: String?): Set<String> =
        header.orEmpty().split(',').map(String::trim).filter(String::isNotEmpty).toSet()
}
