package com.orqen.harness.runtime

/**
 * Admission gate for local project mutations, independent of provider text and approval mode.
 * Read-only exploration is allowed so a plan can name real files and checks.
 */
internal class ManagedPlanFirst(private val enabled: Boolean) {
    var waitingToAdmitMutation: Boolean = false
        private set

    fun beforeTool(
        name: String, planDisplayed: Boolean, hasJournal: Boolean, workingStep: Boolean,
        observationOnlyStep: Boolean = false,
    ): String? {
        if (!enabled || name !in MUTATIONS) return null
        val rejection = when {
            !planDisplayed -> "No files changed. First call work_plan with 2 to 8 concrete steps: name the files or components to change, and how you will verify the work. Then start the next step with work_step when available and retry the edit."
            hasJournal && !workingStep -> "No files changed. Start the next pending plan step with work_step before editing. If all steps are finished or cancelled, report the verified result without further changes."
            observationOnlyStep -> "No files changed. The working step is a source review or final report, not an edit. Finish it with real evidence, then start the appropriate implementation step if one remains."
            else -> null
        }
        waitingToAdmitMutation = rejection != null
        return rejection
    }

    fun userChangedPlan() {
        waitingToAdmitMutation = false
    }

    companion object {
        private val MUTATIONS = MANAGED_LAYOUT_TOOLS + setOf("write_file", "edit_file", "copy_file", "delete_file", "extract_zip")
    }
}
