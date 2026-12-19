package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test

class AssistantProjectDirectoryTest {
    private val first = AssistantProject("first-id", "Engine", "", "GAME", "one/Engine", "engine")
    private val second = AssistantProject("second-id", "Engine", "", "GAME", "two/Engine", "engine-2")
    private val old = AssistantProject("third-id", "Quiet Curie", "", "ANDROID", "one/Engine", "quiet-curie")
    private val local = AssistantProject("local-id", "ร้านค้า", "", "WEBSITE", slug = "store")
    private val projects = listOf(first, second, old, local)

    @Test fun findsExactAndPartialNamesWithoutDiscardingDuplicatesOrOldCloneAliases() {
        assertEquals(listOf(first, second, old), findAssistantProjects(projects, "EnGiNe"))
        assertEquals(listOf(first, second, old), findAssistantProjects(projects, "engin"))
        assertEquals(listOf(local), findAssistantProjects(projects, "ร้าน"))
        assertEquals(listOf(old), findAssistantProjects(projects, "Quiet Curie"))
    }

    @Test fun qualifiedLookupSupportsSameRepositoryClonedTwice() {
        assertEquals(listOf(first, old), findAssistantProjects(projects, "https://github.com/one/Engine.git"))
        assertEquals(listOf(second), findAssistantProjects(projects, "two/Engine"))
        assertEquals(listOf(second), findAssistantProjects(projects, "/workspace/engine-2"))
        assertTrue(findAssistantProjects(projects, "three/Engine").isEmpty())
    }

    @Test fun duplicateCannotBeChosenFromModelIdOrAmbiguousRepository() {
        assertEquals(listOf(first, second, old), duplicateProjectTargets(projects, second.id, "แก้โปรเจกต์ Engine"))
        assertEquals(listOf(first, second, old), duplicateProjectTargets(projects, first.id, "แก้ one/Engine"))
        assertEquals(listOf(first, second, old), duplicateProjectTargets(projects, first.id, "แก้ two/Engine"))
        assertTrue(duplicateProjectTargets(projects, second.id, "แก้ two/Engine").isEmpty())
        assertTrue(duplicateProjectTargets(projects, first.id, "แก้ one/Engine ที่ /workspace/engine").isEmpty())
    }

    @Test fun explicitSearchWorksLocallyButDoesNotCaptureCompoundWork() {
        val reply = requireNotNull(localAssistantProjectSearch("ช่วยหาโปรเจกต์ชื่อ Engine ให้หน่อย", { projects }, true))
        assertTrue("one/Engine" in reply && "two/Engine" in reply && "/workspace/quiet-curie" in reply)
        assertTrue(localAssistantProjectSearch("find project ร้านค้า", { projects }, false)?.contains("/workspace/store") == true)
        assertNull(localAssistantProjectSearch("หาโปรเจกต์ Engine แล้วแก้ให้หน่อย", { projects }, true))
        assertNull(localAssistantProjectSearch("ช่วยแก้โปรเจกต์ Engine", { projects }, true))
    }
}
