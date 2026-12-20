package com.orqen.harness.runtime

import com.orqen.harness.data.CentralMemoryPolicy
import com.orqen.harness.data.MemoryKind
import com.orqen.harness.data.MemoryNote
import com.orqen.harness.data.MemoryAnalysis
import com.orqen.harness.data.MemoryVerification
import com.orqen.harness.data.MemoryOrigin
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** One small file per task. It is not in the workspace or exposed as a model file tool. */
internal class ManagedWorkJournal(
    filesDir: File, private val projectId: String, chatId: String, taskId: String, goal: String,
) {
    private data class Step(
        val title: String, val requiresCheck: Boolean, var phase: String = "pending",
        var observed: String = "", var syntaxPassed: Boolean = false, var blocker: String = "",
        var sourceChanged: Boolean = false,
        var kotlinSourceChanged: Boolean = false,
        var kotlinParserUnavailable: Boolean = false,
        var unresolvedSyntaxChecks: Set<String> = emptySet(),
        var copiedJsonPaths: Map<String, String> = emptyMap(),
        var godotSyntaxRoot: String? = null,
        var otherSyntaxWork: Boolean = false,
        var deletedSource: Boolean = false,
        // Headless evidence must be re-fetched after resuming or mutating files.
        var godotHeadlessCommit: String? = null,
        var externalDependency: GodotExternalDependency? = null,
        var needsExplicitCompletion: Boolean = false,
        var continuationNeedsEdit: Boolean = false,
        var updatedGodotReports: Set<String> = emptySet(),
        var inspectionSources: Set<String> = emptySet(),
        var verifiedLayouts: List<ManagedLayoutReceipt> = emptyList(),
        val after: Set<Int>? = null,
        var autoDeferred: Boolean = false,
        var protectedLayoutDenied: Boolean = false,
    ) {
        val settled get() = phase == "done" || phase == "cancelled"
    }
    private val folder = File(filesDir, ".orqen/work/journal")
    private val file = File(folder, CentralMemoryPolicy.hash("$projectId\u001f$chatId\u001f$taskId") + ".json")
    private val goal = goal.lineSequence().joinToString("\n", transform = ::redactSecrets).take(2400)
    private var savedGoal = ""
    private var handledOwnerPlanAddendum = 0
    var repairCheckpoint: String? = null
        private set

    fun saveRepairCheckpoint(value: String): Boolean {
        if (value.length !in 1..2800) return false
        val before = repairCheckpoint
        repairCheckpoint = value
        if (persist()) return true
        repairCheckpoint = before
        return false
    }
    private val steps = mutableListOf<Step>()
    private val failed = mutableMapOf<String, Pair<String, Boolean>>()
    private val observations = mutableListOf<String>()
    private var godotSyntaxScope: ManagedGodotSyntaxScope? = null

    fun bindGodotSyntaxScope(scope: ManagedGodotSyntaxScope) {
        if (godotSyntaxScope?.id == scope.id) return
        godotSyntaxScope = scope
        val step = steps.getOrNull(activeIndex) ?: return
        // Old journals stored only hashes for unsupported parser calls. Only migrate
        // hashes that resolve to actual Godot files in the verified project root.
        if (!step.requiresCheck || step.unresolvedSyntaxChecks.isEmpty() ||
            GODOT_OTHER_VERIFICATION.containsMatchIn(step.title) || COMPILER_ERROR.containsMatchIn(step.blocker)) return
        val matched = scope.legacyGodotChecks(step.unresolvedSyntaxChecks)
        if (matched.isEmpty()) return
        val old = step.copy()
        step.unresolvedSyntaxChecks -= matched
        rememberGodotSyntaxScope(step, scope)
        if (!persist()) steps[steps.indexOf(step)] = old
    }

    private fun rememberGodotSyntaxScope(step: Step, scope: ManagedGodotSyntaxScope) {
        if (step.godotSyntaxRoot != null && step.godotSyntaxRoot != scope.id) step.otherSyntaxWork = true
        else step.godotSyntaxRoot = scope.id
    }

    val requiresPlan get() = goal.startsWith("ช่วยสร้างตามโจทย์นี้:") ||
        goal.startsWith("Build according to this brief:") ||
        goal.startsWith("Implement the latest plan just approved in this chat") ||
        goal.startsWith("Use this earlier agreed plan only as context")
    private fun prerequisitesReady(index: Int): Boolean = steps[index].after?.all { required ->
        steps.getOrNull(required - 1)?.phase == "done"
    } ?: steps.take(index).all { it.settled || it.phase == "deferred" && !it.autoDeferred }
    private val activeIndex get() = steps.indices.firstOrNull { i ->
        val step = steps[i]
        !step.settled && step.phase != "deferred" && prerequisitesReady(i)
    } ?: -1
    val hasPlan get() = steps.isNotEmpty()
    val hasOutstandingSteps get() = steps.any { !it.settled }
    val hasWorkingStep get() = steps.getOrNull(activeIndex)?.phase == "working"
    val workingStepOnlyObservation get() = steps.getOrNull(activeIndex)
        ?.takeIf { it.phase == "working" }?.let { isOpeningSourceReview(it) || isReportOnly(it) } == true
    fun suggestedToolGroup(): String {
        val next = steps.getOrNull(activeIndex) ?: return "read"
        if (next.requiresCheck || requiresFunctionalCheck(next) || ANDROID_COMPILE_ONLY.matches(next.title.trim())) return "verify"
        return if (Regex("^(?:ตรวจ|อ่าน|สำรวจ|inspect|read|locate|audit)", RegexOption.IGNORE_CASE)
                .containsMatchIn(next.title)) "read" else "edit"
    }

    val waitingExternal get() = steps.getOrNull(activeIndex)
        ?.takeIf { it.phase == "waiting_external" }?.externalDependency

    fun observeGodotDependency(result: GodotVerificationResult): Boolean {
        val dependency = result.waitFor ?: return false
        if (!result.structureValid || result.runtime != GodotRuntimeEvidence.RUNTIME_NOT_VERIFIED) return false
        val index = activeIndex
        val step = steps.getOrNull(index)?.takeIf {
            (it.phase == "working" || it.phase == "blocked" || it.phase == "waiting_external") &&
                acceptsGodotHeadless(it)
        } ?: return false
        val updated = step.copy(phase = "waiting_external", externalDependency = dependency,
            godotHeadlessCommit = null, blocker = redactSecrets(result.detail.lineSequence().last()).take(320))
        if (updated == step) return false
        steps[index] = updated
        if (persist()) return true
        steps[index] = step
        return false
    }

    fun reopenExternalForRepair(): Boolean {
        val i = steps.indexOfFirst { it.phase == "waiting_external" }
        val step = steps.getOrNull(i) ?: return false
        steps[i] = step.copy(phase = "working", blocker = "", externalDependency = null)
        if (persist()) return true
        steps[i] = step
        return false
    }

    val onlyDeferredStepsRemain get() = activeIndex < 0 && steps.any { it.phase == "deferred" }
    val hasBlocker get() = steps.getOrNull(activeIndex)?.phase == "blocked" || onlyDeferredStepsRemain

    fun deferredDetail(): String = steps.withIndex().filter { it.value.phase == "deferred" }
        .joinToString("; ") { (i, step) -> "${i + 1}. ${step.title}" }

    fun activeBlockerDetail(): String? = steps.getOrNull(activeIndex)
        ?.takeIf { it.phase == "blocked" }?.blocker?.takeIf(String::isNotBlank)

    /** Reopen only unfinished implementation, never cancel, skip, or waive a check. */
    fun reopenRemainingWork(reserve: () -> Boolean): ManagedRemainingWork? {
        val index = activeIndex
        val step = steps.getOrNull(index)?.takeIf { it.phase == "blocked" && it.externalDependency == null }
            ?: return null
        if (isReportOnly(step)) return null
        val remaining = ManagedRemainingWork.from(index + 1, step.title, step.blocker) ?: return null
        if (!reserve()) return null
        steps[index] = step.copy(phase = "working", blocker = "",
            needsExplicitCompletion = true, continuationNeedsEdit = true)
        if (persist()) return remaining
        steps[index] = step
        return null
    }

    /**
     * The standalone managed parser cannot verify Kotlin. Offer the existing Android
     * build only for a final syntax step blocked by this capability, not a code error,
     * an unfinished implementation, or a request for functional tests.
     */
    private fun finalAndroidCompileStep(): Step? {
        val last = steps.lastOrNull() ?: return null
        val earlier = steps.dropLast(1)
        if (earlier.isEmpty() || earlier.any { !it.settled } || earlier.none { it.sourceChanged }) return null
        // For a generic syntax step, prefer real Kotlin edits or the parser's typed result.
        // Legacy journals can still identify Kotlin through an explicit capability blocker.
        val identifiesKotlin = KOTLIN_WORD.containsMatchIn(last.title) ||
            (GENERIC_SYNTAX_STEP.matches(last.title.trim()) &&
                (last.kotlinParserUnavailable || last.phase != "blocked" && earlier.any { it.kotlinSourceChanged } ||
                    last.phase == "blocked" && KOTLIN_WORD.containsMatchIn(last.blocker)))
        val kotlinSyntaxOnly = last.requiresCheck && identifiesKotlin &&
            SYNTAX_WORD.containsMatchIn(last.title) && !requiresFunctionalCheck(last) &&
            !RUNTIME_TEST_WORD.containsMatchIn(last.title)
        // Deliberately narrow: an APK build is not proof of gameplay, UI or functional tests.
        return last.takeIf { kotlinSyntaxOnly || ANDROID_COMPILE_ONLY.matches(it.title.trim()) ||
            isLegacyAndroidBuildHandoff(it) }
    }

    /**
     * Older saved plans included a source review and a report of device-testing limitations
     * in the same final step. Recognize that handoff without treating real device tests as builds.
     */
    private fun isLegacyAndroidBuildHandoff(step: Step): Boolean {
        val title = step.title.trim()
        return step.phase == "blocked" && !step.continuationNeedsEdit && step.observed.startsWith("Inspected") &&
            ANDROID_SOURCE_CONSISTENCY.containsMatchIn(title) &&
            ANDROID_REPORT_LIMITS.containsMatchIn(title) &&
            !ANDROID_REAL_TEST_ACTION.containsMatchIn(title) &&
            lacksLocalAndroidCompiler(step.blocker)
    }

    private fun lacksLocalAndroidCompiler(reason: String): Boolean =
        LOCAL_ANDROID_COMPILER.containsMatchIn(reason) &&
            (KOTLIN_CHECK_UNAVAILABLE.containsMatchIn(reason) || LOCAL_GRADLE_MISSING.containsMatchIn(reason))

    fun needsAndroidBuildForKotlin(): Boolean {
        val last = finalAndroidCompileStep() ?: return false
        return last.phase == "blocked" && !hasRealSyntaxError(last) &&
            (last.kotlinParserUnavailable || isLegacyAndroidBuildHandoff(last) ||
                ANDROID_COMPILE_ONLY.matches(last.title.trim()) && lacksLocalAndroidCompiler(last.blocker) ||
                KOTLIN_CHECK_UNAVAILABLE.containsMatchIn(last.blocker) && COMPILER_CAPABILITY.containsMatchIn(last.blocker))
    }

    /** The caller must independently confirm this is an Android project. No build is claimed here. */
    fun deferAndroidBuildIfNeeded(): Boolean {
        if (needsAndroidBuildForKotlin()) return true
        val last = finalAndroidCompileStep() ?: return false
        if (last.phase !in setOf("pending", "working") || hasRealSyntaxError(last) ||
            last.blocker.isNotBlank() && !last.kotlinParserUnavailable) return false
        val old = last.copy()
        last.phase = "blocked"
        last.blocker = "No Kotlin compiler available in managed file tools; verified Android build required."
        if (persist()) return true
        steps[steps.lastIndex] = old
        return false
    }

    private fun hasRealSyntaxError(step: Step): Boolean =
        steps.any { it.unresolvedSyntaxChecks.isNotEmpty() } || COMPILER_ERROR.containsMatchIn(step.blocker)

    /** Lets the app recover between updating the journal and persisting the same build result. */
    fun hasAcceptedAndroidBuildEvidence(): Boolean =
        steps.lastOrNull()?.let { it.phase == "done" && it.observed == ANDROID_BUILD_VERIFIED } == true

    /** Called by the app, never through a model tool, after a verified Android build. */
    fun acceptAndroidBuildEvidence(): Boolean {
        if (!needsAndroidBuildForKotlin()) return false
        val step = steps.last()
        val old = step.copy()
        step.phase = "done"
        step.blocker = ""
        step.observed = ANDROID_BUILD_VERIFIED
        if (persist()) return true
        steps[steps.lastIndex] = old
        return false
    }

    fun initialGroup(): String = when {
        requiresPlan -> "read"
        Regex("""^(?:(?:ช่วย|please)\s*)?(?:ตรวจ(?:ไวยากรณ์|syntax)|ทดสอบ|check syntax|test|validate)""", RegexOption.IGNORE_CASE)
            .containsMatchIn(goal) -> "verify"
        Regex("""^(?:(?:ช่วย|please)\s*)?(?:อ่าน|สำรวจ|read|inspect)""", RegexOption.IGNORE_CASE)
            .containsMatchIn(goal) -> "read"
        else -> "initial"
    }

    init {
        val root = runCatching {
            file.takeIf { it.isFile && it.length() in 1..96_000 }?.readText()?.let(::JSONObject)
        }.getOrNull()
        savedGoal = root?.optString("goal")?.take(2400).orEmpty()
        repairCheckpoint = (root?.opt("repairCheckpoint") as? String)?.takeIf { it.length in 1..2800 }
        val saved = root?.optJSONArray("steps")
        handledOwnerPlanAddendum = root?.optInt("handledOwnerPlanAddendum")?.coerceAtLeast(0) ?: 0
        root?.optJSONArray("observations")?.let { rows ->
            for (i in 0 until minOf(rows.length(), 12)) {
                rows.optString(i).trim().take(160).takeIf(String::isNotBlank)?.let(observations::add)
            }
        }
        if (root?.optInt("schema") == 1 && saved != null && saved.length() in 2..8) {
            repeat(saved.length()) { i ->
                val row = saved.optJSONObject(i) ?: return@repeat
                val title = row.optString("title").take(110)
                if (title.isNotBlank()) steps += Step(title, row.optBoolean("requiresCheck"),
                    row.optString("phase").takeIf { it in setOf("pending", "working", "done", "blocked", "waiting_external", "cancelled", "deferred") } ?: "pending",
                    row.optString("observed").take(120), row.optBoolean("syntaxPassed"), row.optString("blocker").take(320), row.optBoolean("sourceChanged"),
                    row.optBoolean("kotlinSourceChanged"), row.optBoolean("kotlinParserUnavailable"),
                    row.optJSONArray("unresolvedSyntaxChecks")?.let { checks ->
                        (0 until minOf(checks.length(), 24)).mapNotNull { index ->
                            checks.optString(index).takeIf { it.matches(SYNTAX_PATH_DIGEST) }
                        }.toSet()
                    }.orEmpty(),
                    row.optJSONObject("copiedJsonPaths")?.let { paths -> paths.keys().asSequence().take(24)
                        .mapNotNull { path -> paths.optString(path).takeIf { it.matches(Regex("[0-9a-f]{64}")) }?.let { path to it } }.toMap() }.orEmpty(),
                    godotSyntaxRoot = row.optString("godotSyntaxRoot").takeIf { it.matches(SYNTAX_PATH_DIGEST) },
                    otherSyntaxWork = row.optBoolean("otherSyntaxWork"),
                    deletedSource = row.optBoolean("deletedSource"),
                    externalDependency = GodotExternalDependency.entries.firstOrNull { it.name == row.optString("externalDependency") },
                    after = row.optJSONArray("after")?.let { items ->
                        (0 until minOf(items.length(), 8)).mapNotNull { entry ->
                            (items.opt(entry) as? Int)?.takeIf { it in 1..i }
                        }.toSet().takeIf { it.size == items.length() }
                    },
                    autoDeferred = row.optBoolean("autoDeferred"),
                    protectedLayoutDenied = row.optBoolean("protectedLayoutDenied"),
                    needsExplicitCompletion = row.optBoolean("needsExplicitCompletion"),
                    continuationNeedsEdit = row.optBoolean("continuationNeedsEdit"),
                    inspectionSources = row.optJSONArray("inspectionSources")?.let { sources ->
                        (0 until minOf(sources.length(), 2)).mapNotNull { index ->
                            sources.optString(index).takeIf { it.matches(SYNTAX_PATH_DIGEST) }
                        }.toSet()
                    }.orEmpty(),
                    verifiedLayouts = row.optJSONArray("verifiedLayouts")?.let { layouts ->
                        (0 until minOf(layouts.length(), 8)).mapNotNull { index ->
                            layouts.optJSONObject(index)?.let { item ->
                                val source = item.optString("source")
                                val destination = item.optString("destination")
                                val digest = item.optString("sha256")
                                if (source.length in 1..350 && destination.length in 1..350 &&
                                    digest.matches(SYNTAX_PATH_DIGEST)) ManagedLayoutReceipt(source, destination, digest) else null
                            }
                        }
                    }.orEmpty(),
                    updatedGodotReports = GODOT_REPORT_FILES.filterTo(mutableSetOf()) { file ->
                        row.optJSONArray("updatedGodotReports")?.let { entries ->
                            (0 until minOf(entries.length(), GODOT_REPORT_FILES.size)).any { entries.optString(it) == file }
                        } == true
                    })
            }
        }
        persist()
    }

    fun recordPlan(plan: List<String>, checks: Set<Int>, after: Map<Int, Set<Int>> = emptyMap()): Boolean {
        if (hasPlan || plan.size !in 2..8 || after.any { (number, edges) ->
                number !in 1..plan.size || edges.any { it !in 1 until number }
            }) return false
        steps += plan.mapIndexed { index, title -> Step(title, index + 1 in checks ||
            SYNTAX_WORD.containsMatchIn(title) && CHECK_WORD.containsMatchIn(title), after = after[index + 1]) }
        if (persist()) return true
        steps.clear()
        return false
    }

    /** An amendment cannot erase a completed/active step, dependency order or acceptance check. */
    fun revisePending(index: Int, title: String, requiresCheck: Boolean, reason: String): Boolean {
        val current = steps.getOrNull(index - 1)?.takeIf { it.phase == "pending" } ?: return false
        if (title.isBlank() || reason.isBlank() || title.length > 110 || reason.length > 120 ||
            steps.withIndex().any { it.index != index - 1 && it.value.title == title }) return false
        // Requirements cannot be relabeled away. Allow only a change in implementation approach.
        if (current.requiresCheck || requiresFunctionalCheck(current) || ANDROID_COMPILE_ONLY.matches(current.title.trim())) return false
        val revised = current.copy(title = title,
            requiresCheck = requiresCheck || SYNTAX_WORD.containsMatchIn(title) && CHECK_WORD.containsMatchIn(title))
        if (revised == current) return false
        val oldObservations = observations.toList()
        observations.add("Plan step $index revised: ${redactSecrets(reason)}")
        if (observations.size > 12) observations.removeAt(0)
        steps[index - 1] = revised
        if (persist()) return true
        steps[index - 1] = current
        observations.clear()
        observations.addAll(oldObservations)
        return false
    }

    /** Only the live user steering channel may retire a requirement by number. */
    fun applyUserCancellation(message: String): Boolean {
        val number = USER_CANCEL_STEP.matchEntire(message.trim())?.groupValues?.get(1)?.toIntOrNull() ?: return false
        val i = number - 1
        val step = steps.getOrNull(i)?.takeIf { !it.settled } ?: return false
        steps[i] = step.copy(phase = "cancelled", blocker = "", externalDependency = null)
        if (persist()) return true
        steps[i] = step
        return false
    }

    /** The dispatcher saw a real protected-layout denial, not a model assertion. */
    fun observeProtectedLayoutDenial() {
        val step = steps.getOrNull(activeIndex)?.takeIf { it.phase == "working" && expectedLayoutMoves(it) != null } ?: return
        if (step.protectedLayoutDenied) return
        step.protectedLayoutDenied = true
        if (!persist()) step.protectedLayoutDenied = false
    }

    /** Omitted dependencies never make a later step eligible to bypass a real blocker. */
    fun deferProtectedLayoutForIndependentWork(): Boolean {
        val index = activeIndex
        val step = steps.getOrNull(index)?.takeIf { it.phase == "blocked" && it.protectedLayoutDenied } ?: return false
        steps[index] = step.copy(phase = "deferred", autoDeferred = true)
        if (activeIndex > index && persist()) return true
        steps[index] = step
        return false
    }

    /** From the stopped task's durable owner message, never from provider text or tool calls.
     * Deferral changes execution order, not acceptance. A deferred step remains incomplete.
     */
    fun applyOwnerPlanAddendum(addenda: List<String>): Boolean {
        val sequence = addenda.size
        if (sequence <= handledOwnerPlanAddendum) return false
        val text = addenda.lastOrNull()?.trim() ?: return false
        val defer = OWNER_DEFER_STEP.matchEntire(text)
        val retry = OWNER_RETRY_STEP.matchEntire(text)
        val number = (defer ?: retry)?.groupValues?.get(1)?.toIntOrNull() ?: return false
        val index = number - 1
        val step = steps.getOrNull(index) ?: return false
        val next = if (defer != null) {
            if (index != activeIndex || step.phase != "blocked" || !steps.drop(index + 1).any {
                    !it.settled && it.phase != "deferred"
                }) return false
            step.copy(phase = "deferred", autoDeferred = false)
        } else {
            if (step.phase != "deferred" || steps.any { it.phase == "working" }) return false
            step.copy(phase = "pending", needsExplicitCompletion = true, autoDeferred = false, protectedLayoutDenied = false)
        }
        val previous = handledOwnerPlanAddendum
        steps[index] = next
        handledOwnerPlanAddendum = sequence
        if (persist()) return true
        steps[index] = step
        handledOwnerPlanAddendum = previous
        return false
    }

    fun update(index: Int, status: String, reason: String): Boolean {
        val step = steps.getOrNull(index - 1) ?: return false
        if (activeIndex != index - 1) return false
        val old = step.copy()
        when (status) {
            "start" -> {
                if (step.phase == "waiting_external") return false
                step.phase = "working"
                step.blocker = ""
            }
            "done" -> {
                if (step.phase != "working" || missingEvidence(step).isNotEmpty()) return false
                step.phase = "done"
            }
            "blocked" -> {
                if (step.phase != "working" || reason.isBlank()) return false
                if (headlessAlreadyProvesScope(step, reason)) {
                    step.phase = "done"
                    step.blocker = ""
                } else {
                    step.phase = "blocked"
                    step.blocker = redactSecrets(reason).replace(Regex("[\\p{Cc}]"), " ").take(320)
                }
            }
            else -> return false
        }
        if (persist()) return true
        steps[index - 1] = old
        return false
    }

    /**
     * Recover a skipped transition, not a skipped work item. Only a plain opening
     * source review is eligible, and only after real reads of distinct source files.
     * Later edits, tests and reports still require their own completion proof.
     */
    fun finishObservedOpeningInspection(): Boolean {
        val step = steps.firstOrNull() ?: return false
        if (steps.size < 2 || step.phase != "working" || !isOpeningSourceReview(step) ||
            step.inspectionSources.size < 2 || step.blocker.isNotBlank() ||
            step.needsExplicitCompletion || missingEvidence(step).isNotEmpty()) return false
        return update(1, "done", "")
    }

    private fun isOpeningSourceReview(step: Step): Boolean =
        step === steps.firstOrNull() && !step.requiresCheck &&
            SOURCE_REVIEW_START.containsMatchIn(step.title) && SOURCE_REVIEW_OBJECT.containsMatchIn(step.title) &&
            !SOURCE_REVIEW_EXCLUSIONS.containsMatchIn(step.title) &&
            !FUNCTIONAL_WORD.containsMatchIn(step.title.replace("ใช้งานจริง", ""))

    private fun hasSourceText(output: String): Boolean {
        if (output.isBlank()) return false
        val response = runCatching { JSONObject(output) }.getOrNull() ?: return true
        if (!response.has("path") || !response.has("size_bytes")) return true
        return response.optString("kind") == "text" && response.optString("content").isNotBlank()
    }

    fun unfinishedEvidenceDetail(): String {
        val index = activeIndex
        val step = steps.getOrNull(index) ?: return deferredDetail().takeIf(String::isNotBlank)
            ?.let { "; blocker Deferred (not done): $it" }.orEmpty()
        val reason = step.blocker.ifBlank {
            if (step.phase == "pending") "not started"
            else missingEvidence(step).joinToString(", ").ifBlank { "step completion not recorded" }
        }
        return "; blocker ${index + 1}. ${step.title} · $reason"
    }

    fun isCompleted(index: Int): Boolean = steps.getOrNull(index - 1)?.phase == "done"

    /** A final report is evidenced by the actual delivered prose, not a pretend file check. */
    fun finishFinalReport(text: String): Boolean {
        val index = steps.lastIndex
        if (index < 1 || activeIndex != index ||
            steps.take(index).none { it.phase == "done" }) return false
        val step = steps[index]
        if (!isReportOnly(step) || step.phase !in setOf("working", "pending", "blocked") ||
            text.trim().length < 16 || text.trim().all { !it.isLetter() }) return false
        steps[index] = step.copy(phase = "done", observed = "Final report ready", blocker = "")
        if (persist()) return true
        steps[index] = step
        return false
    }

    private fun isReportOnly(step: Step): Boolean =
        !step.requiresCheck && FINAL_REPORT_ONLY.matches(step.title.trim()) && step.unresolvedSyntaxChecks.isEmpty()

    // Per-session, exact-title evidence. A later edit, failure or restart requires a new check.
    private val verifiedNodeChecks = mutableSetOf<Pair<Int, String>>()

    fun observeNodeCheck(title: String): Boolean {
        val index = activeIndex
        val step = steps.getOrNull(index) ?: return false
        if (step.phase != "working" || step.title.trim() != title) return false
        if (!verifiedNodeChecks.add(index to title)) return false
        step.observed = "Owner-approved local check passed: $title"
        return true
    }

    /** Give the model the precise unmet condition, not a generic retry instruction. */
    private fun missingEvidence(step: Step): List<String> = buildList {
        if (isReportOnly(step) && step === steps.lastOrNull()) add("final_reply_required")
        else if (step.observed.isBlank()) add("successful_tool_result")
        val needsGodot = acceptsGodotHeadless(step)
        val needsExactNodeCheck = step.title.trim().let { it.startsWith("Typecheck: ") || it.startsWith("Vitest: ") }
        val hasExactNodeCheck = needsExactNodeCheck && steps.indexOfFirst { it === step }.let {
            (it to step.title.trim()) in verifiedNodeChecks
        }
        if (needsExactNodeCheck && !hasExactNodeCheck) add("approved_project_check_required")
        // Some older journals latched otherSyntaxWork for documentation/data edits. A step
        // explicitly calling the Godot verifier must not require a synthetic parser pass.
        // A known unresolved parser failure or required Kotlin check still cannot be waived.
        val godotSmokeOnly = needsGodot && (!step.otherSyntaxWork ||
            explicitGodotVerifier(step) && step.unresolvedSyntaxChecks.isEmpty() && !step.kotlinParserUnavailable)
        if (step.requiresCheck && !step.syntaxPassed && !godotSmokeOnly) add("syntax_check_passed")
        if (step.unresolvedSyntaxChecks.isNotEmpty()) add("unresolved_syntax_checks")
        if (step.continuationNeedsEdit) add("remaining_implementation_change")
        if (needsGodot && step.godotHeadlessCommit == null) add("verified_godot_headless_required")
        if (needsGodot) godotReportTargets(step).filterNot { it in step.updatedGodotReports }.forEach {
            add("update_report_$it")
        }
        if (needsGodot && GODOT_CLEANUP.containsMatchIn(step.title) && !step.deletedSource)
            add("approved_file_cleanup_evidence")
        if (finalAndroidCompileStep() === step || ANDROID_COMPILE_ONLY.matches(step.title.trim())) add("verified_android_build_required")
        else if (requiresFunctionalCheck(step) && !needsGodot && !hasExactNodeCheck) add("trusted_functional_verification_not_available_in_managed_file_tools")
        // Exact existing copies are evidence for a data-copy step, not a source mutation.
        // If the plan specifies a count, require that many distinct destinations.
        val moveCount = expectedLayoutMoves(step)
        if (moveCount != null && step.verifiedLayouts.size < moveCount)
            add("verified_workspace_moves_${step.verifiedLayouts.size}_of_$moveCount")
        val copyCount = expectedJsonCopies(step)
        if (copyCount != null && step.copiedJsonPaths.size < copyCount) add("verified_json_copies_${step.copiedJsonPaths.size}_of_$copyCount")
        if (MUTATION_WORD.containsMatchIn(step.title) && !step.sourceChanged &&
            !(copyCount != null && step.copiedJsonPaths.size >= copyCount)) add("source_mutation")
    }

    private fun expectedLayoutMoves(step: Step): Int? {
        val title = step.title.trim()
        if (!LAYOUT_MOVE_STEP.containsMatchIn(title) || SOURCE_NAME_REFACTOR.containsMatchIn(title)) return null
        // Persisted, distinct destinations, with an explicit count when the plan supplies it.
        return LAYOUT_MOVE_COUNT.find(step.title)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..8 } ?: 1
    }

    fun observeVerifiedLayout(receipt: ManagedLayoutReceipt) {
        val step = steps.firstOrNull { it.phase == "working" } ?: return
        if (!receipt.sha256.matches(SYNTAX_PATH_DIGEST) || receipt.source == receipt.destination) return
        val previous = step.verifiedLayouts
        if (previous.any { it.destination == receipt.destination } || previous.size >= 8) return
        step.verifiedLayouts = previous + receipt
        if (!persist()) step.verifiedLayouts = previous
    }

    fun revalidateActiveLayouts(matches: (ManagedLayoutReceipt) -> Boolean) {
        val step = steps.getOrNull(activeIndex) ?: return
        val previous = step.verifiedLayouts
        val verified = previous.filter { runCatching { matches(it) }.getOrDefault(false) }
        if (verified == previous) return
        step.verifiedLayouts = verified
        if (!persist()) {
            step.verifiedLayouts = previous
            error("Could not persist refreshed layout evidence.")
        }
    }

    private fun expectedJsonCopies(step: Step): Int? {
        if (!step.title.contains("JSON", true) ||
            !Regex("คัดลอก|copy|import|จาก.*(?:คิท|kit)|from.*(?:kit|import)", RegexOption.IGNORE_CASE).containsMatchIn(step.title)) return null
        // Only explicit counts are enforced; the model remains responsible for plan requirements.
        return Regex("(?:JSON\\s*(\\d+)|(\\d+)\\s*(?:JSON|ชุด|files?))", RegexOption.IGNORE_CASE)
            .find(step.title)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
            ?.toIntOrNull()?.takeIf { it in 1..24 }
    }

    fun revalidateActiveCopies(fingerprint: (String) -> String) {
        val step = steps.getOrNull(activeIndex) ?: return
        val verified = step.copiedJsonPaths.filter { (path, digest) ->
            runCatching { fingerprint(path) == digest }.getOrDefault(false)
        }
        if (verified != step.copiedJsonPaths) {
            val previous = step.copiedJsonPaths
            step.copiedJsonPaths = verified
            if (!persist()) step.copiedJsonPaths = previous
            check(step.copiedJsonPaths == verified) { "Could not persist refreshed copy evidence." }
        }
    }

    fun activeVerifiedCopyCount(): Int = steps.firstOrNull { it.phase == "working" }?.copiedJsonPaths?.size ?: 0

    fun stepRejection(index: Int, status: String): String {
        val nextIndex = activeIndex
        val step = steps.getOrNull(index - 1)
        val reason = when {
            step == null -> "invalid_step"
            index - 1 != nextIndex -> "step_out_of_order"
            status == "done" && step.phase != "working" -> "start_step_first"
            status == "done" && missingEvidence(step).isNotEmpty() -> "missing_evidence"
            else -> "invalid_transition_or_missing_blocker_reason"
        }
        val next = steps.getOrNull(nextIndex)
        return JSONObject().put("code", "PLAN_STEP_REJECTED")
            .put("reason", reason).put("requested_step", index)
            .put("next_step", nextIndex + 1).put("phase", next?.phase.orEmpty())
            .put("missing_evidence", JSONArray(next?.let(::missingEvidence).orEmpty()))
            .put("suggested_group", suggestedToolGroup())
            .put("next_action", "Start the next step if needed; collect the missing evidence. Request another tool group if needed. " +
                "Do not repeat successful writes. If verification is genuinely unavailable, record a specific blocked reason; never claim a test passed.")
            .toString()
    }

    /** A missing shell is not a blocker for local JSON copy. Do not reopen unrelated
     * blocked verification steps or pretend that a copy is a runtime test. */
    fun reopenImportedJsonCopyBlocker(): Boolean {
        val index = activeIndex
        val step = steps.getOrNull(index) ?: return false
        if (step.phase != "blocked" || !step.title.contains("JSON", ignoreCase = true) ||
            !Regex("shell|คัดลอก|copy", RegexOption.IGNORE_CASE).containsMatchIn(step.blocker)) return false
        val old = step.copy()
        step.phase = "working"
        step.blocker = ""
        if (persist()) return true
        steps[index] = old
        return false
    }

    fun reopenGodotToolsBlocker(): Boolean {
        val index = activeIndex
        val step = steps.getOrNull(index) ?: return false
        if (step.phase != "blocked" || !GODOT_SMOKE_CHECK.containsMatchIn(step.title + " " + step.blocker) ||
            !GODOT_TOOL_MISSING.containsMatchIn(step.blocker) || COMPILER_ERROR.containsMatchIn(step.blocker)) return false
        val keepOptionalFiles = !step.deletedSource && GODOT_CLEANUP.containsMatchIn(step.title) &&
            LEGACY_GODOT_TOOL_REQUEST.containsMatchIn(step.title) &&
            GODOT_CLEANUP_NOT_AUTHORIZED.containsMatchIn(step.blocker) &&
            !GODOT_OTHER_VERIFICATION.containsMatchIn(step.title) &&
            goal.isNotBlank() && !GODOT_DESTRUCTIVE_REQUEST.containsMatchIn(GODOT_RETAIN_DIRECTIVE.replace("$goal\n$savedGoal", ""))
        // Narrow migration for a legacy agent-generated tool-request step: no user cleanup
        // request, no approved deletion. Keep all files and preserve the headless evidence gate.
        val reopened = if (keepOptionalFiles)
            step.copy(title = "Godot headless smoke test (retain existing files)", phase = "working",
                blocker = "", observed = "", syntaxPassed = false, godotHeadlessCommit = null)
            else step.copy(phase = "working", blocker = "")
        steps[index] = reopened
        if (persist()) return true
        steps[index] = step
        return false
    }

    /** A saved, verification-only step can need a native check without a new edit. */
    fun needsCurrentGodotSmoke(): Boolean {
        val step = steps.getOrNull(activeIndex) ?: return false
        return canReceiveGodotSmoke(step) && step.godotHeadlessCommit == null &&
            !GODOT_CLEANUP.containsMatchIn(step.title)
    }

    private fun canReceiveGodotSmoke(step: Step): Boolean = acceptsGodotHeadless(step) &&
        (step.phase in setOf("pending", "working", "waiting_external") ||
            step.phase == "blocked" && legacyGodotCapabilityBlocker(step))

    /** Only a typed attestation produced by the real verifier can satisfy a headless step. */
    fun observeGodotSmoke(commit: String): Boolean {
        if (!com.orqen.harness.cloud.CloudArtifactProof.exactCommit(commit, commit) && !commit.matches(Regex("local:[0-9a-f]{64}"))) return false
        val index = activeIndex
        val step = steps.getOrNull(index)?.takeIf(::canReceiveGodotSmoke) ?: return false
        if (step.godotHeadlessCommit == commit) return false
        val old = step.copy()
        step.phase = "working"
        step.externalDependency = null
        step.blocker = ""
        step.godotHeadlessCommit = commit
        step.observed = if (commit.startsWith("local:")) "Godot local headless verified: ${commit.removePrefix("local:").take(12)}" else "Godot headless verified: ${commit.take(12)}"
        if (persist()) return true
        steps[index] = old
        return false
    }

    // Some providers send their final text without closing the numbered verification step.
    // Commit the transition only while the current step still holds genuine native evidence.
    fun finishVerifiedGodotStep(): Boolean {
        val index = activeIndex
        val step = steps.getOrNull(index) ?: return false
        return !step.needsExplicitCompletion && acceptsGodotHeadless(step) && step.godotHeadlessCommit != null &&
            update(index + 1, "done", "")
    }

    private fun acceptsGodotHeadless(step: Step): Boolean {
        // Tool IDs use underscores, which count as word characters. Normalize the
        // exact verifier ID before classifying titles, including saved legacy plans.
        val title = GODOT_VERIFIER_IDENTIFIER.replace(step.title, "verify Godot")
        if (GODOT_OTHER_VERIFICATION.containsMatchIn(title) || GODOT_DEVICE_SCOPE.containsMatchIn(title) ||
            GODOT_EXTRA_IMPLEMENTATION.containsMatchIn(title)) return false
        if (explicitGodotVerifier(step) || GODOT_SMOKE_CHECK.containsMatchIn(title) ||
            GODOT_PROJECT_CHECK.containsMatchIn(title)) return true
        val root = godotSyntaxScope?.id ?: return false
        return step.requiresCheck && step.godotSyntaxRoot == root && !requiresFunctionalCheck(step)
    }

    private fun explicitGodotVerifier(step: Step): Boolean = VERIFIER_ACTION_PREFIX.containsMatchIn(step.title)

    private fun godotReportTargets(step: Step): Set<String> =
        if (!explicitGodotVerifier(step) || !GODOT_REPORT_UPDATE.containsMatchIn(step.title)) emptySet()
        else GODOT_REPORT_FILES.filterTo(mutableSetOf()) { Regex(
            "(?<![A-Za-z0-9_])" + Regex.escape(it.removeSuffix(".md")) + "(?:\\.md)?(?![A-Za-z0-9_])",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(step.title) }

    private fun headlessAlreadyProvesScope(step: Step, reason: String): Boolean =
        !step.needsExplicitCompletion && acceptsGodotHeadless(step) && step.godotHeadlessCommit != null &&
            (isOutsideHeadlessScope(reason) || explicitGodotVerifier(step) &&
                GODOT_SYNTAX_CAPABILITY.containsMatchIn(reason) && !COMPILER_ERROR.containsMatchIn(reason)) &&
            missingEvidence(step).isEmpty()

    private fun isOutsideHeadlessScope(reason: String): Boolean =
        GODOT_DEVICE_SCOPE.containsMatchIn(reason) && GODOT_NOT_COVERED.containsMatchIn(reason) &&
            !COMPILER_ERROR.containsMatchIn(reason)

    private fun legacyGodotCapabilityBlocker(step: Step): Boolean =
        !COMPILER_ERROR.containsMatchIn(step.blocker) &&
            (isOutsideHeadlessScope(step.blocker) || GODOT_TOOL_MISSING.containsMatchIn(step.blocker) ||
                explicitGodotVerifier(step) && GODOT_SYNTAX_CAPABILITY.containsMatchIn(step.blocker) ||
                COMPILER_CAPABILITY.containsMatchIn(step.blocker) && SYNTAX_WORD.containsMatchIn(step.blocker) ||
                step.godotSyntaxRoot == godotSyntaxScope?.id && step.godotSyntaxRoot != null &&
                    step.blocker.startsWith("Syntax not verified:"))

    fun invalidateGodotSmoke() {
        steps.getOrNull(activeIndex)?.godotHeadlessCommit = null
    }

    fun continuationHint(): String {
        if (!hasPlan) return "Save a work plan with 2 to 8 steps using work_plan, then execute it with real tools."
        val next = activeIndex
        val step = steps.getOrNull(next)
        val action = if (step != null && step === steps.lastOrNull() && isReportOnly(step))
            "Return the final summary as a normal assistant reply. No more tools are needed for this report. Separate verified results from anything not tested."
        else if (step?.phase == "working" && missingEvidence(step).isEmpty())
            "The active step already has the required evidence. Mark it done using work_step; do not repeat the tool."
        else stepRejection(next + 1, "done")
        return "Continue the same task, not a new implementation. " + resumeHint() + "\n" + action
    }

    /** A successful file action or a real check is evidence. The model's claim alone is not. */
    fun observe(tool: String, path: String, succeeded: Boolean, changed: Boolean, output: String): MemoryNote? {
        var learning: MemoryNote? = null
        val entry = RuntimeNotificationPrivacy.action(tool, path)
        if (changed && succeeded) {
            verifiedNodeChecks.clear()
            failed[path]?.let {
                failed[path] = it.first to true
                rememberObservation("Repaired after syntax failure" + (entry?.fileName?.let { ": $it" } ?: ""))
            }
            // A check made before an edit cannot verify the new file.
            steps.firstOrNull { it.phase == "working" }?.let {
                it.syntaxPassed = false
                it.godotHeadlessCommit = null
                it.continuationNeedsEdit = false
                if (tool == "delete_file") it.deletedSource = true
                val reportFile = path.lowercase(java.util.Locale.ROOT)
                if (reportFile in godotReportTargets(it)) {
                    if (tool == "delete_file") it.updatedGodotReports -= reportFile
                    else if (tool == "edit_file" || tool == "write_file") it.updatedGodotReports += reportFile
                }
                val scope = godotSyntaxScope
                if (scope?.contains(path) == true) rememberGodotSyntaxScope(it, scope)
                else if (!ManagedSyntaxPlan.isGodotPath(path) || scope != null) it.otherSyntaxWork = true
                persist()
            }
        }
        val checked = tool == "check_syntax" && succeeded && output.startsWith("Syntax check passed.")
        if (tool == "check_syntax" && output.startsWith("Syntax check failed")) {
            val category = syntaxKind(output)
            rememberObservation("Syntax check failed" + (entry?.fileName?.let { ": $it" } ?: "") +
                (category?.let { " ($it)" } ?: ""))
            if (category != null && entry?.fileName != null && failed.size < 16) failed[path] = category to false
        }
        if (checked) {
            rememberObservation("Syntax checked" + (entry?.fileName?.let { ": $it" } ?: ""))
            val previous = failed.remove(path)
            val safeFile = entry?.fileName
            if (previous?.second == true && safeFile != null) {
                val category = previous.first
                val analysis = MemoryAnalysis(
                    situation = "A syntax check failed in $safeFile ($category).",
                    action = "The same file was edited and checked again. For similar errors, inspect the reported line and adjacent delimiters before making a targeted edit.",
                    outcome = "The syntax checker passed afterwards. Syntax only; runtime behavior was not tested.",
                    verification = MemoryVerification.VERIFIED_CHECK,
                )
                learning = CentralMemoryPolicy.clean(MemoryNote(
                    kind = MemoryKind.FIX, title = "$category in ${safeFile.substringAfterLast('.')}",
                    details = analysis.summary(),
                    scope = CentralMemoryPolicy.hash(projectId), signature = CentralMemoryPolicy.hash(category),
                    origin = MemoryOrigin.AI, allowAi = true, analysis = analysis,
                ))
            }
        }
        val step = steps.firstOrNull { it.phase == "working" }
        if (step != null && succeeded && tool == "read_file" && isOpeningSourceReview(step) &&
            step.inspectionSources.size < 2 && INSPECTION_SOURCE_PATH.containsMatchIn(path) &&
            hasSourceText(output)) {
            val digest = CentralMemoryPolicy.hash(path)
            if (digest !in step.inspectionSources) {
                val previous = step.inspectionSources
                step.inspectionSources += digest
                if (!persist()) step.inspectionSources = previous
            }
        }
        if (step != null && tool == "copy_file" && succeeded &&
            (output.startsWith("Copied ") || output.startsWith("Destination already matches imported data"))) {
            val digest = Regex("SHA-256 ([0-9a-f]{64})").find(output)?.groupValues?.get(1)
            if (digest != null && step.copiedJsonPaths[path] != digest && (path in step.copiedJsonPaths || step.copiedJsonPaths.size < 24)) {
                step.copiedJsonPaths = step.copiedJsonPaths + (path to digest)
                step.observed = "Verified imported JSON copy"
                persist()
            }
        }
        var clearedSyntaxFailure = false
        if (step != null && tool == "check_syntax") {
            if (checked) {
                step.otherSyntaxWork = true
                // Only a successful recheck of the same file can clear a real parse failure.
                val digest = CentralMemoryPolicy.hash(path)
                steps.forEach {
                    if (digest in it.unresolvedSyntaxChecks) {
                        it.unresolvedSyntaxChecks = it.unresolvedSyntaxChecks - digest
                        clearedSyntaxFailure = true
                    }
                }
            } else if (output == ManagedSyntaxPlan.GODOT_UNAVAILABLE && godotSyntaxScope?.contains(path) == true) {
                // Capability hint, not a failed parse, and never positive evidence.
                rememberGodotSyntaxScope(step, checkNotNull(godotSyntaxScope))
                step.unresolvedSyntaxChecks -= CentralMemoryPolicy.hash(path)
                persist()
            } else {
                step.syntaxPassed = false
                step.otherSyntaxWork = true
                if (ManagedSyntaxPlan.isKotlinPath(path) && output == ManagedSyntaxPlan.KOTLIN_UNAVAILABLE) {
                    step.kotlinParserUnavailable = true
                    step.blocker = output
                } else {
                    if (step.unresolvedSyntaxChecks.size < 24) {
                        step.unresolvedSyntaxChecks = step.unresolvedSyntaxChecks + CentralMemoryPolicy.hash(path)
                    }
                    step.blocker = entry?.fileName?.let { "Syntax not verified: $it" } ?: "Syntax not verified"
                }
                persist()
            }
        }
        if (step != null && (checked || succeeded && (changed || tool in OBSERVATION_TOOLS))) {
            val newKotlinEvidence = changed && ManagedSyntaxPlan.isKotlinPath(path) && !step.kotlinSourceChanged
            if (changed) step.sourceChanged = true
            if (newKotlinEvidence) step.kotlinSourceChanged = true
            val evidence = if (checked) "Syntax checked" else if (changed) "File changed" else "Inspected"
            val observed = entry?.fileName?.let { "$evidence: $it" } ?: evidence
            if (step.observed != observed || checked && !step.syntaxPassed || newKotlinEvidence || clearedSyntaxFailure) {
                step.observed = observed
                if (checked) {
                    step.syntaxPassed = true
                    step.blocker = ""
                }
                persist()
            }
        }
        return learning
    }

    fun checklist(): String = steps.mapIndexed { i, step ->
        val icon = when (step.phase) { "done" -> "✓"; "working" -> "◐"; "blocked" -> "!"; "waiting_external" -> "⏳"; "deferred" -> "↷"; "cancelled" -> "×"; else -> "○" }
        "$icon ${i + 1}. ${step.title}" + (step.blocker.takeIf(String::isNotBlank)?.let { " · $it" } ?: "")
    }.joinToString("\n")

    fun resumeHint(): String {
        if (!hasPlan) return ""
        val done = steps.count { it.phase == "done" }
        val rest = steps.mapIndexedNotNull { i, step ->
            if (step.settled) null else "${i + 1}. ${step.title}: ${step.phase}"
        }.take(4).joinToString("\n")
        return "Saved task state: $done of ${steps.size} steps had observed evidence. Inspect files before relying on it; do not replay completed actions. " +
            "Use original step numbers. Remaining steps:\n$rest".take(650) +
            if (steps.any { it.phase == "deferred" })
                "\nDeferred step(s) ${steps.indices.filter { steps[it].phase == "deferred" }.joinToString { (it + 1).toString() }}. " +
                    "Do only subsequent work that does not require the deferred work. Do not repeat, cancel, or mark the deferred steps complete."
            else ""
    }

    private fun rememberObservation(text: String) {
        if (observations.lastOrNull() == text) return
        observations += text.take(160)
        if (observations.size > 12) observations.removeAt(0)
        persist()
    }

    private fun persist(): Boolean =
        runCatching {
            Files.createDirectories(folder.toPath())
            val root = JSONObject().put("schema", 1).put("goal", savedGoal.ifBlank { goal }).put("observations", JSONArray(observations))
                .put("repairCheckpoint", repairCheckpoint).put("handledOwnerPlanAddendum", handledOwnerPlanAddendum)
                .put("steps", JSONArray(steps.map { step -> JSONObject().put("title", step.title)
                    .put("requiresCheck", step.requiresCheck).put("phase", step.phase)
                    .put("observed", step.observed).put("syntaxPassed", step.syntaxPassed).put("blocker", step.blocker)
                    .put("sourceChanged", step.sourceChanged).put("externalDependency", step.externalDependency?.name)
                    .put("deletedSource", step.deletedSource)
                    .put("godotSyntaxRoot", step.godotSyntaxRoot)
                    .put("otherSyntaxWork", step.otherSyntaxWork)
                    .put("after", step.after?.let { JSONArray(it.toList()) })
                    .put("autoDeferred", step.autoDeferred)
                    .put("protectedLayoutDenied", step.protectedLayoutDenied)
                    .put("needsExplicitCompletion", step.needsExplicitCompletion)
                    .put("continuationNeedsEdit", step.continuationNeedsEdit)
                    .put("updatedGodotReports", JSONArray(step.updatedGodotReports.toList()))
                    .put("inspectionSources", JSONArray(step.inspectionSources.toList()))
                    .put("kotlinSourceChanged", step.kotlinSourceChanged)
                    .put("kotlinParserUnavailable", step.kotlinParserUnavailable)
                    .put("unresolvedSyntaxChecks", JSONArray(step.unresolvedSyntaxChecks.toList()))
                    .put("copiedJsonPaths", JSONObject(step.copiedJsonPaths))
                    .put("verifiedLayouts", JSONArray(step.verifiedLayouts.map {
                        JSONObject().put("source", it.source).put("destination", it.destination).put("sha256", it.sha256)
                    })) }))
            val temporary = Files.createTempFile(folder.toPath(), "journal-", ".tmp")
            try {
                Files.write(temporary, root.toString().toByteArray(Charsets.UTF_8))
                Files.move(temporary, file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } finally { Files.deleteIfExists(temporary) }
        }.isSuccess

    private fun syntaxKind(text: String) = when {
        text.contains("unexpected token", true) -> "Unexpected token"
        text.contains("unexpected end", true) || text.contains("was never closed", true) -> "Unclosed expression"
        text.contains("indentationerror", true) -> "Indentation error"
        text.contains("syntaxerror", true) -> "Syntax error"
        else -> null
    }

    private fun requiresFunctionalCheck(step: Step): Boolean =
        GODOT_RUNTIME_CHECK.containsMatchIn(step.title) ||
            !isOpeningSourceReview(step) && CHECK_WORD.containsMatchIn(step.title) && FUNCTIONAL_WORD.containsMatchIn(step.title)

    companion object {
        internal fun isOwnerPlanCommand(text: String): Boolean =
            OWNER_DEFER_STEP.matches(text.trim()) || OWNER_RETRY_STEP.matches(text.trim())

        const val ANDROID_BUILD_VERIFIED = "Android APK build verified; runtime behavior not tested"
        val OWNER_DEFER_STEP = Regex("""(?:defer\s+step|พัก\s*ขั้นตอน(?:ที่)?)\s*#?\s*([1-8])(?:\s*ครับ|\s*ค่ะ)?[.!]?""", RegexOption.IGNORE_CASE)
        val OWNER_RETRY_STEP = Regex("""(?:retry\s+step|กลับไปทำ\s*ขั้นตอน(?:ที่)?)\s*#?\s*([1-8])(?:\s*ครับ|\s*ค่ะ)?[.!]?""", RegexOption.IGNORE_CASE)
        val USER_CANCEL_STEP = Regex("""(?:cancel\s+step|ยกเลิก\s*ขั้นตอน(?:ที่)?)\s*#?\s*([1-8])(?:\s*ครับ|\s*ค่ะ)?[.!]?""", RegexOption.IGNORE_CASE)
        val SYNTAX_WORD = Regex("syntax|ไวยากรณ์", RegexOption.IGNORE_CASE)
        val GENERIC_SYNTAX_STEP = Regex(
            """(?:ตรวจ(?:สอบ)?\s*(?:syntax|ไวยากรณ์)\s*(?:ของ)?\s*ไฟล์(?:\s*ที่\s*(?:แก้(?:ไข)?|เขียน|สร้าง|เพิ่ม)(?:\s*ขึ้น)?(?:\s*ใหม่)?)?(?:\s*และสรุป(?:สิ่งที่ตรวจได้/ยังไม่ได้|ผล)?|\s*)|(?:check|verify)\s+(?:the\s+)?syntax\s+of\s+(?:the\s+)?(?:changed|modified|edited|written|created|new)\s+files(?:\s+and\s+summari[sz]e(?:\s+(?:the\s+)?results)?)?)""",
            RegexOption.IGNORE_CASE,
        )
        val SOURCE_REVIEW_START = Regex("""^\s*(?:ตรวจ(?:สอบ)?|อ่าน|สำรวจ|inspect\b|read\b|audit\b|review\b)""", RegexOption.IGNORE_CASE)
        val SOURCE_REVIEW_OBJECT = Regex("""ไฟล์|ซอร์ส|โค้ด|ระบบ|ファイル|\b(?:files?|source|code|scripts?|implementation|system)\b""", RegexOption.IGNORE_CASE)
        val SOURCE_REVIEW_EXCLUSIONS = Regex(
            """ทดสอบ|ยืนยัน|รัน|แก้|สร้าง|เพิ่ม|ปรับ|ลบ|บันทึก|หน้าจอ|การแสดงผล|ไวยากรณ์|อัปเดต|ผลลัพธ์|สรุป|เขียน|\b(?:tests?|verify|validate|syntax|run|build|smoke|deploy|rendering|runtime|behavior|gameplay|check_syntax|verify_godot|headless|edit|fix|modify|change|changes|implement|add|write|remove|delete|create|update|record|document|report|summari[sz]e|APK|UI)\b""",
            RegexOption.IGNORE_CASE,
        )
        val INSPECTION_SOURCE_PATH = Regex("""\.(?:gd|tscn|gdshader|kt|kts|java|py|[jt]sx?|cs|c|cc|cpp|h|hpp|rs|go|swift|dart|vue|svelte|html|css|lua|rb|php|sh)\z""", RegexOption.IGNORE_CASE)
        val CHECK_WORD = Regex("ทดสอบ|ตรวจ|check|test|verify", RegexOption.IGNORE_CASE)
        val KOTLIN_WORD = Regex("""\bKotlin\b|\.kts?\b""", RegexOption.IGNORE_CASE)
        val KOTLIN_CHECK_UNAVAILABLE = Regex("""ไม่\s*(?:รองรับ|มี|สามารถ)|unavailable|unsupported|not support|supports only|no\s+(?:Kotlin\s+)?compiler|no build|cannot (?:check|compile)""", RegexOption.IGNORE_CASE)
        val ANDROID_SOURCE_CONSISTENCY = Regex(
            """^ตรวจสอบความสอดคล้องของ(?:ไฟล์|ซอร์ส|โค้ด)|^(?:check|verify|review) (?:the )?(?:consistency of|source consistency)""",
            RegexOption.IGNORE_CASE,
        )
        val ANDROID_REPORT_LIMITS = Regex(
            """(?:แจ้ง|อธิบาย|ยืนยัน|ระบุ|สรุป)ข้อจำกัด(?:เรื่อง)?(?:การ)?\s*(?:build|บิลด์|คอมไพล์|ทดสอบ)|(?:report|note|document|confirm) (?:the )?(?:(?:local|device|build|test) )*limitations""",
            RegexOption.IGNORE_CASE,
        )
        val ANDROID_REAL_TEST_ACTION = Regex(
            """(?:และ|แล้ว)\s*(?:รัน|ทดสอบ|ติดตั้ง|ลองใช้|ตรวจบน)|\b(?:and|then)\s+(?:run|test|exercise|install|deploy)\b""",
            RegexOption.IGNORE_CASE,
        )
        val LOCAL_ANDROID_COMPILER = Regex("""Gradle|Kotlin\s+(?:compiler|verifier)|Android\s+build""", RegexOption.IGNORE_CASE)
        val LOCAL_GRADLE_MISSING = Regex(
            """\bno (?:local )?(?:Gradle|Android build tools?)\b|\b(?:Gradle|Android build tools?) (?:is |are )?(?:missing|not installed)\b""",
            RegexOption.IGNORE_CASE,
        )
        val COMPILER_ERROR = Regex("""syntax error|pars(?:e|ing) error|compil(?:e|er|ation) error|unresolved reference|type mismatch|expected parameter|e:\s+file:|ไวยากรณ์ผิด|คอมไพล์\s*ไม่ผ่าน""", RegexOption.IGNORE_CASE)
        val LAYOUT_MOVE_STEP = Regex(
            """^(?:ย้าย|เปลี่ยนชื่อ|จัดย้าย|จัดโครงสร้าง.*(?:ย้าย|เปลี่ยนชื่อ)|(?:move|relocate|rename)\b)""", RegexOption.IGNORE_CASE,
        )
        // An identifier refactor is an exact text edit, not a filesystem move.
        val SOURCE_NAME_REFACTOR = Regex(
            """^(?:(?:rename|move|relocate)\s+(?:(?:the|a|an|existing|kotlin|java|typescript|python)\s+){0,4}(?:variables?|methods?|functions?|symbols?|classes?|parameters?|identifiers?|constants?|enums?)\b|(?:เปลี่ยนชื่อ|ย้าย)\s*(?:ตัวแปร|ฟังก์ชัน|เมธอด|คลาส|พารามิเตอร์|ค่าคงที่))""",
            RegexOption.IGNORE_CASE,
        )
        val LAYOUT_MOVE_COUNT = Regex("""\b(\d+)\s*(?:paths?|folders?|directories|files?|โฟลเดอร์|ไดเรกทอรี|ไฟล์)""", RegexOption.IGNORE_CASE)
        val SYNTAX_PATH_DIGEST = Regex("[0-9a-f]{64}")
        val COMPILER_CAPABILITY = Regex("check_syntax|checker|parser|compile|คอมไพล์|เครื่องมือตรวจ", RegexOption.IGNORE_CASE)
        val RUNTIME_TEST_WORD = Regex("test|ทดสอบ|gameplay|runtime|functional|browser|หน้าจอ|\\bUI\\b", RegexOption.IGNORE_CASE)
        val ANDROID_COMPILE_ONLY = Regex("(?:verify |check |run )?(?:android (?:compilation|build)|(?:compile|build) (?:android|apk)|apk build|kotlin compilation)|(?:ตรวจสอบ|ตรวจ|ทดสอบการ)?(?:การ)?(?:คอมไพล์|บิลด์|สร้าง)\\s*(?:Android|APK|Kotlin)", RegexOption.IGNORE_CASE)
        val GODOT_SMOKE_CHECK = Regex("headless|smoke[ -]?test", RegexOption.IGNORE_CASE)
        val GODOT_REPORT_FILES = setOf("worklog.md", "roadmap.md")
        val GODOT_REPORT_UPDATE = Regex("อัปเดต|อัพเดต|ปรับปรุง|บันทึก|update|edit|write|record", RegexOption.IGNORE_CASE)
        val GODOT_SYNTAX_CAPABILITY = Regex(
            "(?:\\bsyntax_check_passed\\b|\\bcheck_syntax\\b)", RegexOption.IGNORE_CASE,
        )
        val GODOT_VERIFIER_IDENTIFIER = Regex("""\bverify_godot\b""", RegexOption.IGNORE_CASE)
        val GODOT_PROJECT_CHECK = Regex(
            """(?:^\s*(?:ตรวจ(?:สอบ)?|ทดสอบ|verify|check|validate|test)[^;]{0,100}\b(?:Godot|GDScript)\b|^\s*Godot\s+(?:validation|verification|import)\b)""",
            RegexOption.IGNORE_CASE,
        )
        val GODOT_OTHER_VERIFICATION = Regex(
            """APK|AAB|signing|play.?store|gameplay|เกมเพลย์|ทดสอบการเล่น|ทดสอบบนมือถือ|เล่นจริง|แสดงผลบนอุปกรณ์|browser|integration|deploy|push|\bUI\b|\b(?:Kotlin|Gradle|Python|JavaScript|TypeScript|JSON|unit tests?|performance|FPS)\b|ประสิทธิภาพ|\.kts?\b|\.py\b|\.js\b""",
            RegexOption.IGNORE_CASE,
        )
        val VERIFIER_ACTION_PREFIX = Regex("""^\s*(?:(?:รัน|เรียก|ใช้|ทดสอบ|ตรวจ(?:สอบ)?|run|use|call|check|test|verify)\s*)?verify_godot\b""", RegexOption.IGNORE_CASE)
        val GODOT_EXTRA_IMPLEMENTATION = Regex("""(?:และ|\band\b|\bthen\b)\s*(?:เพิ่ม|สร้าง|เขียน|ปรับโค้ด|แก้ระบบ|implement\b|add\b|create\b|write\b)""", RegexOption.IGNORE_CASE)
        val GODOT_DEVICE_SCOPE = Regex("""gameplay|rendering|Android (?:UI|device|screen)|กราฟิก|แสดงผล|หน้าจอ|กดปุ่ม|เปิดเล่น|ทดสอบด้วยมือ|ทดสอบการเล่น|เล่นจริง|เกมเพลย์|บนมือถือ""", RegexOption.IGNORE_CASE)
        val GODOT_NOT_COVERED = Regex("""ไม่ได้|ยังไม่|ไม่สามารถ|แยก|not verified|not tested|not covered|not supported|cannot|manual test""", RegexOption.IGNORE_CASE)
        val FINAL_REPORT_ONLY = Regex(
            """(?:สรุป(?:ผล(?:การทดสอบ)?|งาน(?:ที่ทำ)?|สิ่งที่ทำ(?:และสิ่งที่ยัง(?:ไม่ได้ทดสอบ|ทดสอบไม่ได้))?|การเปลี่ยนแปลง(?:และ(?:ผล(?:ทดสอบ)?|ข้อจำกัด))?)|(?:summari[sz]e|report) (?:the )?(?:results|changes|findings|what was (?:done|tested))(?: and (?:limitations|remaining limitations|what (?:was not tested|remains untested)))?|final (?:report|summary))[.!]?""",
            RegexOption.IGNORE_CASE,
        )
        val GODOT_CLEANUP = Regex("""delete|remove|cleanup|clean up|เก็บ\s*กวาด|ลบไฟล์""", RegexOption.IGNORE_CASE)
        val LEGACY_GODOT_TOOL_REQUEST = Regex("""^(?:ขอ\s*tool group|request\s+tool\s+group)""", RegexOption.IGNORE_CASE)
        val GODOT_CLEANUP_NOT_AUTHORIZED = Regex("""ไม่(?:ได้)?รับอนุญาต|ยังไม่อนุมัติ|ยกเลิกตามคำสั่งให้เก็บไฟล์เดิม|not (?:been )?(?:approved|authorized)|without (?:approval|permission)""", RegexOption.IGNORE_CASE)
        val GODOT_RETAIN_DIRECTIVE = Regex("""(?:โดย)?(?:ไม่ต้อง|ไม่|ห้าม|อย่า)\s*ลบ(?:ไฟล์)?|\b(?:without|no|do not|don't|never)\s+(?:deleting|delete|removing|remove|cleanup)\b""", RegexOption.IGNORE_CASE)
        val GODOT_DESTRUCTIVE_REQUEST = Regex("""delete|remove|cleanup|clean up|prune|ลบ|เก็บ\s*กวาด|กำจัด|เอา.{0,50}ออก""", RegexOption.IGNORE_CASE)
        val GODOT_TOOL_MISSING = Regex("""tool group|ไม่มี|ไม่\s*(?:รองรับ|ได้|สามารถ)|not available|unavailable|unsupported|\bno\b.{0,80}\b(?:godot|tool|engine|runtime)\b""", RegexOption.IGNORE_CASE)
        val GODOT_RUNTIME_CHECK = Regex("""(?:godot.*(?:headless|เกมเพลย์|gameplay|runtime)|(?:run|launch|ทดสอบ|รัน).*godot|(?:test|verify|ทดสอบ).*gds(?:cript|\b)|(?:check|verify|ตรวจ).*syntax.*\.gd\b)""", RegexOption.IGNORE_CASE)
        val FUNCTIONAL_WORD = Regex("ใช้งานจริง|กดปุ่ม|เบราว์เซอร์|หน้าจอ|build|APK|browser|functional|playwright|click|\\bUI\\b", RegexOption.IGNORE_CASE)
        val MUTATION_WORD = Regex("^(สร้าง|เขียน|แก้|เพิ่ม|ปรับ|อัปเดต|create|write|edit|add|update|implement)\\b|^(สร้าง|เขียน|แก้|เพิ่ม|ปรับ)", RegexOption.IGNORE_CASE)
        val OBSERVATION_TOOLS = setOf("list_files", "inspect_project", "read_file", "read_zip")
    }
}
