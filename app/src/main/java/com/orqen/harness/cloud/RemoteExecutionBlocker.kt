package com.orqen.harness.cloud

import java.io.IOException

/** Classify infrastructure failures before presenting diagnostics to coding agents. */
internal enum class RemoteExecutionBlocker(val guidance: String) {
    ACTIONS_DISABLED("GitHub Actions is disabled for the connected account. Contact GitHub Support. Your pushed commit is unchanged."),
    AUTHENTICATION("Connect GitHub again in Settings and check the selected account."),
    PERMISSION("The connected account cannot access this workflow. Check repository and Actions access."),
    RATE_LIMITED("GitHub is rate limiting requests. Wait before refreshing; do not push again."),
    UNAVAILABLE("GitHub is temporarily unreachable. Refresh status before any retry."),
    REQUEST_REJECTED("GitHub rejected this workflow request. Check the selected branch and workflow in GitHub."),
    CHECK_STATUS("A build may already have been requested for this commit. Refresh GitHub before trying again.");

    companion object {
        fun actionsDisabled(error: Throwable) = error is GitHubApiException &&
            error.statusCode in setOf(403, 422) &&
            Regex("actions (?:has been|is(?: currently)?) disabled for (?:this|your) (?:user|account)", RegexOption.IGNORE_CASE)
                .containsMatchIn(error.apiMessage)

        fun from(error: Throwable): RemoteExecutionBlocker = when {
            actionsDisabled(error) -> ACTIONS_DISABLED
            error is GitHubApiException && (error.rateLimited || error.statusCode == 429) -> RATE_LIMITED
            error is GitHubApiException && error.unauthorized -> AUTHENTICATION
            error is GitHubApiException && (error.forbidden || error.notFound) -> PERMISSION
            error is GitHubApiException && error.conflict -> REQUEST_REJECTED
            error is IOException || error is GitHubApiException && error.statusCode in 500..599 -> UNAVAILABLE
            else -> REQUEST_REJECTED
        }
    }
}
