package com.orqen.harness.ui

import com.orqen.harness.runtime.WorkspaceSurvey
import org.junit.Assert.*
import org.junit.Test

class ProjectAutoBuildIntentTest {
    @Test fun reportedZipAndPlanDoesNotBuildEvenWhenTheWorkspaceHasNewFiles() {
        val request = "แตกไฟล์ .ai/Kyzer_Pixel_Game_Project_Kit _1_.zip ไว้ใน .ai แล้วทำการสำรวจโฟลเดอร์ทั้งหมดและวางแผนสร้างเกม"
        assertFalse(ProjectAutoBuildIntent.allows(request, WorkspaceSurvey.READ_ONLY_MARKER, true))
        assertFalse(ProjectAutoBuildIntent.allows(request, "", false))
    }

    @Test fun readOnlyAndTextTurnsDontBuildAnExistingDirtyWorkspace() {
        assertFalse(ProjectAutoBuildIntent.allows("อ่านไฟล์แล้ววางแผน", "", true))
        assertFalse(ProjectAutoBuildIntent.allows("ขอแผนสร้างเกม", "", true))
        assertFalse(ProjectAutoBuildIntent.allows("เพิ่มหน้าหลัก", "", false))
        assertFalse(ProjectAutoBuildIntent.allows("บิลด์ APK ได้ไหม", "", false))
    }

    @Test fun aRealEditOrAnExplicitBuildRequestCanBuild() {
        assertTrue(ProjectAutoBuildIntent.allows("เพิ่มหน้าหลัก", "", true))
        assertTrue(ProjectAutoBuildIntent.allows("ช่วยบิลด์ APK", "", false))
        assertTrue(ProjectAutoBuildIntent.allows("Please build the Android APK", "", false))
    }
    @Test fun realChangesInConversationalRequestNoLongerNeedCommandVerb() {
        assertTrue(ProjectAutoBuildIntent.allows("ตรงหน้าล็อกอินอ่ะ อยากให้ปุ่มอยู่ข้างล่าง", "", true))
        assertFalse(ProjectAutoBuildIntent.allows("ตรงหน้าล็อกอินอ่ะ อยากให้ปุ่มอยู่ข้างล่าง", "", false))
    }

    @Test fun userMayDisablePublishingEvenIfEditsWereMade() {
        assertFalse(ProjectAutoBuildIntent.allows("แก้ปุ่มให้หน่อย แต่ไม่ต้องบิลด์", "", true))
        assertFalse(ProjectAutoBuildIntent.allows("Fix the button, do not push", "", true))
    }
}
