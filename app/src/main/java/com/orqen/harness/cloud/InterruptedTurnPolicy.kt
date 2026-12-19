package com.orqen.harness.cloud

internal enum class InterruptedTurnAction { NONE, CLEAR, SHOW_RESULT, ASK_RESUME }

internal object InterruptedTurnPolicy {
    fun pendingAction(pending: PendingCloudCompletion?, record: CloudBuildRecord?): InterruptedTurnAction {
        if (pending == null) return InterruptedTurnAction.NONE
        if (pending.published) return InterruptedTurnAction.CLEAR
        if (record != null && record.projectId == pending.projectId && record.chatId == pending.chatId &&
            (record.taskId == pending.taskId || record.messageId == pending.messageId) &&
            record.status == CloudBuildStatus.SUCCEEDED && record.apkFileExists &&
            record.apkProof?.let { it.matches(record, it.repository, record.headSha) } == true) {
            return InterruptedTurnAction.SHOW_RESULT
        }
        return InterruptedTurnAction.ASK_RESUME
    }
}
