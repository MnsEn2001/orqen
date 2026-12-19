package com.orqen.harness.ui
import org.junit.Assert.*
import org.junit.Test

class ProjectIdeaPickerTest {
    @Test fun thaiCalculator() {
        val offer = ProjectIdeaPicker.forPrompt("ผมต้องการให้คุณสร้างเครื่องคิดเลข")!!
        assertEquals(5, offer.choices.map { it.draft }.toSet().size)
        assertEquals("เริ่มแบบพื้นฐาน", offer.choices.first().label)
        assertTrue(offer.choices.any { "ตรีโกณมิติ" in it.draft })
    }
    @Test fun englishAndOtherArchetypes() {
        assertTrue(ProjectIdeaPicker.forPrompt("Please build me a calculator!")!!.choices.any { it.label == "Scientific calculator" })
        assertTrue(ProjectIdeaPicker.forPrompt("Build a website")!!.choices.any { it.label == "Portfolio" })
        assertTrue(ProjectIdeaPicker.forPrompt("Build a notes app")!!.choices.any { it.label == "Markdown" })
    }
    @Test fun preciseNotIntercepted() {
        listOf("Create a calculator in Kotlin with local history.", "Can you build a calculator?", "Build a calculator?",
            "สร้างเครื่องคิดเลขแบบวิทยาศาสตร์", "ช่วยแก้เครื่องคิดเลข", "สมมติผมต้องการให้คุณสร้างเครื่องคิดเลข",
            "'Build a calculator'").forEach { assertNull(it, ProjectIdeaPicker.forPrompt(it)) }
    }
    @Test fun messageBindingAndExplicitLanguage() {
        val brief = "ผมต้องการให้คุณสร้างเครื่องคิดเลข"
        val offer = ProjectIdeaPicker.forPrompt(brief, "en")!!
        assertEquals("Start with the basics", offer.choices.first().label)
        assertEquals(offer, ProjectIdeaPicker.forMessage("user-1", brief, offer.messageId("user-1")))
        assertNull(ProjectIdeaPicker.forMessage("user-2", brief, offer.messageId("user-1")))
        assertNull(ProjectIdeaPicker.forPrompt(brief, "ja"))
    }
    @Test fun freshOnly() {
        assertNotNull(ProjectIdeaPicker.shouldOffer(true, true, false, "Build a calculator"))
        assertNull(ProjectIdeaPicker.shouldOffer(false, true, false, "Build a calculator"))
        assertNull(ProjectIdeaPicker.shouldOffer(true, false, false, "Build a calculator"))
        assertNull(ProjectIdeaPicker.shouldOffer(true, true, true, "Build a calculator"))
    }
    @Test fun genericFirstDraft() {
        assertTrue(ProjectIdeaPicker.forPrompt("Build a weather dashboard")!!.choices.all { "weather dashboard" in it.draft })
        assertTrue(ProjectIdeaPicker.forPrompt("ช่วยสร้างแอปพยากรณ์อากาศหน่อย")!!.choices.all { "แอปพยากรณ์อากาศ" in it.draft && "หน่อย" !in it.draft })
        assertNull(ProjectIdeaPicker.forPrompt("Build an offline weather dashboard"))
        assertNull(ProjectIdeaPicker.forPrompt("Build a weather dashboard with rain alerts"))
        assertNull(ProjectIdeaPicker.forPrompt("สร้างแอปพยากรณ์อากาศที่รองรับพยากรณ์รายชั่วโมง"))
    }

    @Test fun confirmationKeepsTheOriginalBriefAndEveryCheckedChoice() {
        val original = "ช่วยสร้างเครื่องคิดเลข"
        val offer = ProjectIdeaPicker.forPrompt(original)!!
        val confirmed = ProjectIdeaPicker.confirmedPrompt(offer, original, setOf(1, 2, 99), "ขอสีเข้ม")!!
        assertTrue(original in confirmed)
        assertTrue(offer.choices[1].draft in confirmed)
        assertTrue(offer.choices[2].draft in confirmed)
        assertFalse(offer.choices[0].draft in confirmed)
        assertTrue("ขอสีเข้ม" in confirmed)
    }

    @Test fun confirmationAllowsOnlyAdditionalTextButRejectsAnEmptySelection() {
        val original = "Build a website"
        val offer = ProjectIdeaPicker.forPrompt(original)!!
        assertNull(ProjectIdeaPicker.confirmedPrompt(offer, original, emptySet(), " "))
        assertNull(ProjectIdeaPicker.confirmedPrompt(offer, original, setOf(-1), ""))
        assertTrue("Use a large font" in ProjectIdeaPicker.confirmedPrompt(
            offer, original, emptySet(), "Use a large font",
        )!!)
    }
}
