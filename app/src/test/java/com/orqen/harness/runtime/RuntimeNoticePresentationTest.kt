package com.orqen.harness.runtime

import com.orqen.harness.R
import com.orqen.harness.model.RunPhase
import com.orqen.harness.ui.AppStrings
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RuntimeNoticePresentationTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val base = RuntimeNotice(1, "p", "c", 100, phase = RunPhase.WAITING_FIRST_RESPONSE)
    private fun render(n: RuntimeNotice?, stage: RuntimeTaskStage? = null) =
        RuntimeNoticePresentation.render(n, stage, stopping = false) { id, args -> AppStrings.get(app, id, *args) }

    @Test fun compactChipContainsOnlyActivityAndChangesWithEachTool() {
        val read = render(base.copy(phase = RunPhase.EXECUTING_TOOL,
            toolName = "read_file", lastAction = RuntimeNoticeAction("Read", "maps.json")))
        val copy = render(base.copy(phase = RunPhase.EXECUTING_TOOL,
            toolName = "copy_file", lastAction = RuntimeNoticeAction("Copy", "races.json")))
        assertEquals(AppStrings.get(app, R.string.rt_notice_read_short), read.chip)
        assertEquals(AppStrings.get(app, R.string.rt_notice_copy_short), copy.chip)
        assertNotEquals(read.icon, copy.icon)
        assertTrue(read.title.endsWith("maps.json"))
        assertTrue(copy.title.endsWith("races.json"))
        assertFalse(copy.chip.contains("races.json"))
        assertFalse(copy.chip.any(Char::isDigit))
    }

    @Test fun providerWaitKeepsActualResultAndShadeShowsRecentStepsWithoutModelText() {
        val newest = RuntimeNoticeToolResult(RuntimeNoticeAction("Copy", "maps.json"), true)
        val old = RuntimeNoticeToolResult(RuntimeNoticeAction("Read", "README.md"), null)
        val n = base.copy(recentTools = listOf(newest, old), hasPlan = true)
        val result = render(n)
        assertTrue(result.title.endsWith("maps.json"))
        val copyLabel = AppStrings.get(app, R.string.rt_notice_copy_short)
        assertTrue(result.title.startsWith(AppStrings.get(app, R.string.rt_notice_tool_finished, copyLabel)))
        assertEquals("✓ $copyLabel", result.chip)
        assertTrue(result.lines.contains(AppStrings.get(app, R.string.rt_notice_waiting_provider)))
        assertTrue(result.lines.any { it.endsWith("README.md") && it.contains(
            AppStrings.get(app, R.string.rt_notice_tool_ended, AppStrings.get(app, R.string.rt_notice_read_short))) })
        assertFalse(result.lines.any { it.contains("maps.json") })
        assertEquals(AppStrings.get(app, R.string.rt_notice_plan_short), result.lines[1])
        val failed = render(n.copy(recentTools = listOf(newest.copy(succeeded = false))))
        assertTrue(failed.title.startsWith(AppStrings.get(app, R.string.rt_notice_tool_failed, copyLabel)))
        assertEquals(android.R.drawable.ic_dialog_alert, failed.icon)
        val build = render(n, RuntimeTaskStage.CLOUD_BUILDING)
        assertEquals(AppStrings.get(app, R.string.rt_notice_chip_building), build.chip)
        assertTrue(build.lines.any { it.endsWith("maps.json") })
    }
}
