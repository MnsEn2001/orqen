package com.orqen.harness.runtime

/** Only a failed explicit branch lookup can trigger the empty-repository fallback. */
internal fun mayRetryUnbornClone(branch: String?, output: String): Boolean =
    !branch.isNullOrBlank() && output.lineSequence().any { line ->
        line.trim().equals("fatal: Remote branch $branch not found in upstream origin", ignoreCase = false)
    }

internal fun emptyCloneProbeArguments(url: String): List<String> =
    listOf("ls-remote", "--refs", "--exit-code", "--", url)

internal fun provedNoAdvertisedGitRefs(result: Pair<Int, String>): Boolean =
    result.first == 2 && result.second.isBlank()

/** Prove the successful branchless clone is empty before assigning an unborn default branch.
 * Never turn a wrong branch or a detached/nonempty clone into an empty project. */
internal suspend fun bindEmptyCloneHead(
    branch: String,
    run: suspend (List<String>) -> Pair<Int, String>,
): Boolean {
    if (branch.isBlank() || branch.startsWith('-') || branch.length > 240 || branch.any { it.isISOControl() }) return false
    val ref = "refs/heads/$branch"
    if (run(listOf("check-ref-format", ref)).first != 0) return false
    val head = run(listOf("symbolic-ref", "--quiet", "HEAD"))
    if (head.first != 0 || !head.second.trim().startsWith("refs/heads/")) return false
    if (run(listOf("rev-parse", "--verify", "--quiet", "HEAD")).first != 1) return false
    val refs = run(listOf("for-each-ref", "--count=1", "--format=%(refname)"))
    if (refs.first != 0 || refs.second.isNotBlank()) return false
    return run(listOf("symbolic-ref", "HEAD", ref)).first == 0
}
