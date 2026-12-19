package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AndroidBuildResumeJournalTest {
    @get:Rule val folder = TemporaryFolder()
    private val title = "ตรวจสอบความสอดคล้องของไฟล์ที่แก้ทั้งหมดและยืนยันข้อจำกัดเรื่องการ build/ทดสอบบนอุปกรณ์"
    private val reason = "ตรวจความสอดคล้องแบบอ่านไฟล์เสร็จแล้ว แต่เครื่องมือชุดนี้ไม่มี Gradle หรืออุปกรณ์ Android จึงยืนยันผล build/การทำงานจริงไม่ได้ ต้องรอผลจากระบบบิลด์บน GitHub"

    private fun journal() = ManagedWorkJournal(folder.root, "stampak", "chat", "task", "Update the map")
    private fun blocked(
        step: String = title, blocker: String = reason, inspect: Boolean = true, changed: Boolean = true,
        parseFailure: Boolean = false,
    ): ManagedWorkJournal {
        val journal = journal()
        assertTrue(journal.recordPlan(listOf(if (changed) "Update Kotlin source" else "Inspect existing source", step), emptySet()))
        assertTrue(journal.update(1, "start", ""))
        journal.observe(if (changed) "edit_file" else "read_file", "Main.kt", true, changed, "Source")
        assertTrue(journal.update(1, "done", ""))
        assertTrue(journal.update(2, "start", ""))
        if (inspect) journal.observe("read_file", "Main.kt", true, false, "Inspected Kotlin")
        if (parseFailure) journal.observe("check_syntax", "config.json", false, false, "Syntax check failed (exit 1)")
        assertTrue(journal.update(2, "blocked", blocker))
        return journal()
    }

    @Test fun savedStampakPlanCanHandOffWithoutReplayingAndOnlySettleFromVerifiedBuild() {
        val restored = blocked()
        assertTrue(restored.needsAndroidBuildForKotlin())
        assertTrue(restored.deferAndroidBuildIfNeeded())
        assertTrue(restored.hasOutstandingSteps)
        assertTrue(restored.checklist().startsWith("✓ 1. Update Kotlin source"))
        assertFalse(ManagedWorkJournal(folder.root, "other", "chat", "task", "").needsAndroidBuildForKotlin())
        assertFalse(ManagedWorkJournal(folder.root, "stampak", "other", "task", "").needsAndroidBuildForKotlin())
        assertFalse(restored.hasAcceptedAndroidBuildEvidence())
        assertTrue(restored.acceptAndroidBuildEvidence())
        assertTrue(journal().hasAcceptedAndroidBuildEvidence())
        assertFalse(journal().hasOutstandingSteps)
        assertTrue(folder.root.resolve(".orqen/work/journal").listFiles()!!.any {
            it.readText().contains("runtime behavior not tested")
        })
        assertFalse(journal().acceptAndroidBuildEvidence())
    }

    @Test fun anExplicitDeviceTestCannotBeSatisfiedWithAnApk() {
        val restored = blocked(step = "$title และรันทดสอบบนเครื่องจริง")
        assertFalse(restored.needsAndroidBuildForKotlin())
        assertFalse(restored.acceptAndroidBuildEvidence())
        assertTrue(restored.hasOutstandingSteps)
    }

    @Test fun explicitNewBuildStepCanHandOffWhenGradleIsNotInstalled() {
        assertTrue(blocked(step = "Build APK", blocker = "Gradle is not installed on this device.").needsAndroidBuildForKotlin())
    }

    @Test fun knownCompilerErrorDoesNotBecomeMissingTool() {
        assertFalse(blocked(blocker = "Unresolved reference in Main.kt; $reason").needsAndroidBuildForKotlin())
    }

    @Test fun knownParseErrorIsNotCleared() {
        assertFalse(blocked(parseFailure = true).needsAndroidBuildForKotlin())
    }

    @Test fun unobservedReviewDoesNotBecomeBuildOnly() {
        assertFalse(blocked(inspect = false).needsAndroidBuildForKotlin())
    }

    @Test fun explanationWithoutSavedWorkIsNotAnAutomaticBuild() {
        assertFalse(blocked(changed = false).needsAndroidBuildForKotlin())
    }
}
