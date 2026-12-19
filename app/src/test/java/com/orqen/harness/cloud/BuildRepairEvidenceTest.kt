package com.orqen.harness.cloud

import com.orqen.harness.model.ChangeItem
import com.orqen.harness.model.RuntimeEvent
import org.junit.Assert.*
import org.junit.Test

class BuildRepairEvidenceTest {
    @Test fun anotherSessionAndTextAreNotEvidenceForRebuilding() {
        val evidence = BuildRepairEvidence()
        assertNull(evidence.observe(RuntimeEvent.SessionStarted("repair")))
        assertNull(evidence.observe(RuntimeEvent.FilesChanged("other", listOf(ChangeItem("app/Main.kt", 2, 1)))))
        assertNull(evidence.observe(RuntimeEvent.SessionCompleted("other")))
        assertNull(evidence.observe(RuntimeEvent.AssistantDelta("repair", "Fixed")))
        assertEquals(false, evidence.observe(RuntimeEvent.SessionCompleted("repair")))
    }

    @Test fun localFixCanRebuildButChangingWorkflowOrFailingDoesNot() {
        fun session(vararg paths: String) = BuildRepairEvidence().apply {
            observe(RuntimeEvent.SessionStarted("repair"))
            observe(RuntimeEvent.FilesChanged("repair", paths.map { ChangeItem(it, 1, 1) }))
        }
        assertEquals(true, session("settings.gradle.kts", "gradle.properties")
            .observe(RuntimeEvent.SessionCompleted("repair")))
        assertEquals(false, session("app/Engine.kt", ".github/workflows/android-build.yml")
            .observe(RuntimeEvent.SessionCompleted("repair")))
        assertEquals(false, session("app/Engine.kt").observe(RuntimeEvent.SessionFailed("repair", "offline")))
    }
}
