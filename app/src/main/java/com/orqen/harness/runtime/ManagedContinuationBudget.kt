package com.orqen.harness.runtime

/** Per-exchange recovery keeps the same transcript. Only actual mutation or
 * verification progress renews the working window; resource ceilings remain task-wide. */
internal class ManagedContinuationBudget {
    private var providerRetriesInWindow = 0
    private var providerRetries = 0
    private var cutoffs = 0
    var cutoffStreak = 0
        private set

    fun reserveProviderRetry(): Boolean {
        if (providerRetriesInWindow >= 12 || providerRetries >= 64) return false
        providerRetriesInWindow++
        providerRetries++
        return true
    }

    fun reserveCutoffRetry(): Boolean {
        if (cutoffStreak >= CUTOFF_WINDOW || cutoffs >= 64) return false
        cutoffs++
        cutoffStreak++
        return true
    }

    fun advanced() {
        providerRetriesInWindow = 0
        cutoffStreak = 0
    }

    companion object { const val CUTOFF_WINDOW = 5 }
}

/** Runtime evidence expires as soon as the agent changes game inputs again. */
internal class ManagedGodotCycle {
    private var checks = 0
    private val attemptedRoots = hashSetOf<java.nio.file.Path>()
    private val approvalBlocks = hashMapOf<java.nio.file.Path, String>()
    private val localProofs = hashMapOf<java.nio.file.Path, String>()
    private val outcomes = hashMapOf<java.nio.file.Path, GodotRuntimeEvidence>()
    private val diagnostics = hashMapOf<java.nio.file.Path, String>()
    private val prompted = hashSetOf<java.nio.file.Path>()
    var changedGameInputs = false
        private set

    fun mutation(path: String) {
        if (!path.endsWith("/project.godot", true) &&
            path.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT) !in GAME_INPUTS) return
        attemptedRoots.clear()
        outcomes.clear()
        localProofs.clear()
        diagnostics.clear()
        prompted.clear()
        changedGameInputs = true
    }

    fun approvalBlock(root: java.nio.file.Path): String? = approvalBlocks[root]

    fun recordApprovalBlock(root: java.nio.file.Path, reason: String) {
        // A refusal or timeout is not a smoke-test attempt, and an edit must not
        // turn the same in-flight task's refusal into another approval prompt.
        approvalBlocks[root] = reason
    }

    fun cannotRun(root: java.nio.file.Path): String? = approvalBlock(root) ?: when {
        checks >= 12 -> "Godot reached the 12-check limit for this run."
        root in attemptedRoots -> "Godot already checked this version. Make a relevant repair before retesting."
        else -> null
    }

    fun reserve(root: java.nio.file.Path): Boolean {
        if (cannotRun(root) != null) return false
        attemptedRoots.add(root)
        checks++
        return true
    }

    fun record(root: java.nio.file.Path, evidence: GodotRuntimeEvidence, detail: String) {
        outcomes[root] = evidence
        if (evidence == GodotRuntimeEvidence.RUNTIME_TEST_FAILED) diagnostics[root] = detail
    }

    fun rememberLocalProof(root: java.nio.file.Path, evidence: String?) {
        if (evidence != null) localProofs[root] = evidence else localProofs.remove(root)
    }

    fun localProof(root: java.nio.file.Path): String? = localProofs[root]

    fun invalidateLocalProof(root: java.nio.file.Path) {
        localProofs.remove(root)
        outcomes.remove(root)
        attemptedRoots.remove(root)
    }

    fun lastRepairDiagnostic(root: java.nio.file.Path): String? = diagnostics[root]

    fun takeRepairDiagnostic(root: java.nio.file.Path): String? =
        diagnostics[root]?.takeIf { prompted.add(root) }

    val attempted get() = checks != 0
    fun evidence(root: java.nio.file.Path) = outcomes[root]
    fun isVerified(root: java.nio.file.Path) = evidence(root) == GodotRuntimeEvidence.RUNTIME_TEST_PASSED

    private companion object {
        val GAME_INPUTS = setOf("godot", "gd", "gdshader", "tscn", "tres", "scn", "res", "json", "csv", "cfg",
            "png", "webp", "svg", "wav", "ogg")
    }
}
