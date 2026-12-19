package com.orqen.harness.runtime

import com.orqen.harness.R
import com.orqen.harness.model.RunPhase

/** Project model status, never reasoning or provider prose. UI uses one stable system notification. */
internal object RuntimeNoticePresentation {
    data class Content(val title: String, val lines: List<String>, val chip: String, val icon: Int)
    private data class Glyph(val label: Int, val icon: Int)

    private fun glyph(tool: String?) = when (tool) {
        "Read", "List files", "Find files", "Search files" ->
            Glyph(R.string.rt_notice_read_short, android.R.drawable.ic_menu_search)
        "Copy" -> Glyph(R.string.rt_notice_copy_short, R.drawable.ic_notice_copy)
        "Edit", "Write" -> Glyph(R.string.rt_notice_write_short, android.R.drawable.ic_menu_edit)
        "Delete" -> Glyph(R.string.rt_notice_delete_short, android.R.drawable.ic_menu_delete)
        "Check syntax" -> Glyph(R.string.rt_notice_test_short, android.R.drawable.checkbox_on_background)
        "Browser" -> Glyph(R.string.rt_notice_browser_short, android.R.drawable.ic_menu_view)
        "Install tool" -> Glyph(R.string.rt_notice_install_short, android.R.drawable.stat_sys_download)
        "Terminal" -> Glyph(R.string.rt_notice_terminal_short, R.drawable.ic_notice_terminal)
        else -> Glyph(R.string.rt_notice_tool_short, R.drawable.ic_notification)
    }

    fun render(
        notice: RuntimeNotice?, stage: RuntimeTaskStage?, stopping: Boolean,
        label: (Int, Array<out Any>) -> String,
    ): Content {
        fun text(id: Int, vararg args: Any) = label(id, args)
        fun resultLine(item: RuntimeNoticeToolResult, withFile: Boolean): String {
            val status = when (item.succeeded) {
                true -> R.string.rt_notice_tool_finished
                false -> R.string.rt_notice_tool_failed
                null -> R.string.rt_notice_tool_ended
            }
            val name = text(status, text(glyph(item.action.label).label))
            return if (withFile) RuntimeNotificationPrivacy.cardLine(name, item.action.fileName) else name
        }
        val activeTool = notice?.toolName?.let(RuntimeNotificationPrivacy::toolName)
        val recent = notice?.recentTools.orEmpty()
        val last = recent.firstOrNull()
        val waiting = notice?.phase == RunPhase.WAITING_FIRST_RESPONSE
        val working = notice?.phase == RunPhase.EXECUTING_TOOL
        val holdResult = waiting && last != null
        val planning = waiting && last == null && notice?.hasPlan == true
        val (title, chip, icon) = when {
            stopping -> Triple(text(R.string.rt_exec_stopping), text(R.string.rt_notice_chip_stopping), android.R.drawable.ic_media_pause)
            notice?.approval != null -> Triple(text(R.string.rt_notice_approval_short), text(R.string.rt_notice_chip_approval), android.R.drawable.ic_dialog_alert)
            stage != null -> Triple(text(stage.label), text(when (stage) {
                RuntimeTaskStage.LOCAL_BUILD, RuntimeTaskStage.CLOUD_BUILDING -> R.string.rt_notice_chip_building
                RuntimeTaskStage.FINALIZING -> R.string.rt_notice_chip_summarizing
                else -> stage.label
            }), android.R.drawable.ic_popup_sync)
            working -> {
                val op = glyph(activeTool)
                val operation = text(op.label)
                val detail = notice.lastAction?.takeIf { it.label == activeTool }?.fileName
                Triple(RuntimeNotificationPrivacy.cardLine(operation, detail), operation, op.icon)
            }
            holdResult && last != null -> {
                val operation = glyph(last.action.label)
                val compact = when (last.succeeded) {
                    true -> "✓ " + text(operation.label)
                    false -> "! " + text(operation.label)
                    null -> text(operation.label)
                }
                Triple(resultLine(last, true), compact,
                    if (last.succeeded == false) android.R.drawable.ic_dialog_alert else operation.icon)
            }
            planning -> Triple(text(R.string.rt_notice_plan_short), text(R.string.rt_notice_plan_short), R.drawable.ic_notice_plan)
            notice?.reasoningVisible == true -> Triple(text(R.string.rt_notice_think_short), text(R.string.rt_notice_think_short), R.drawable.ic_notice_thinking)
            else -> {
                val status = when (notice?.phase) {
                    RunPhase.WAITING_FIRST_RESPONSE -> R.string.rt_notice_waiting_provider
                    RunPhase.PREPARING_RUNTIME, RunPhase.STARTING_PROCESS, RunPhase.CONNECTING_PROVIDER -> R.string.rt_notice_start_short
                    RunPhase.STREAMING -> R.string.rt_notice_reply_short
                    RunPhase.RECOVERING -> R.string.rt_notice_recover_short
                    else -> R.string.rt_notice_active_short
                }
                Triple(text(status), text(if (waiting) R.string.rt_notice_wait_short else status), R.drawable.ic_notification)
            }
        }
        val lines = if (stopping || notice?.approval != null) emptyList() else buildList {
            if (holdResult && stage == null || planning) add(text(R.string.rt_notice_waiting_provider))
            if (notice?.hasPlan == true && !planning) add(text(R.string.rt_notice_plan_short))
            (if (holdResult && stage == null) recent.drop(1) else recent).take(3)
                .forEach { add(resultLine(it, true)) }
        }
        // Short critical text is deliberately activity-only. The single native clock belongs to detail.
        return Content(title, lines, chip, icon)
    }
}
