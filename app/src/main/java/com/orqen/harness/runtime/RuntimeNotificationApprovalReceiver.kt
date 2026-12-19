package com.orqen.harness.runtime

import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

/** Receives only immutable, explicit, ephemeral PendingIntents from the app's own notification. */
class RuntimeNotificationApprovalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val approved = when (intent.action) {
            ALLOW, ALLOW_ALWAYS -> true
            DENY -> false
            else -> return
        }
        val lock = context.getSystemService(KeyguardManager::class.java) ?: return
        if (lock.isDeviceLocked || lock.isKeyguardLocked) return
        val path = intent.data?.takeIf { it.scheme == "orqen-approval" && it.authority == "runtime" }
            ?.pathSegments ?: return
        if (path.size != 5) return
        val (generation, project, session, approval, fingerprint) = path
        val live = AgentRunHost.runtimeNotice.value ?: return
        if (generation != live.generation.toString() || project != live.projectId ||
            session != live.sessionId || approval != live.approval?.approvalId
        ) return
        val request = AgentRunHost.liveApprovalRequest(live.projectId, live.chatId) ?: return
        if (request.approvalId != approval || request.sessionId != session) return
        if (RuntimeNotificationPrivacy.approvalFingerprint(request) != fingerprint) return
        if (approved && (Build.VERSION.SDK_INT < 31 ||
                RuntimeNotificationPrivacy.directApprovalDetails(request) == null)) return
        val remember = intent.action == ALLOW_ALWAYS
        if (remember && !request.canRememberForProject) return
        AgentRunHost.respondToProjectApproval(request, approved, remember)
    }

    companion object {
        private const val ALLOW = "com.orqen.harness.notification.ALLOW_ONCE"
        private const val ALLOW_ALWAYS = "com.orqen.harness.notification.ALLOW_PROJECT_EDITS"
        private const val DENY = "com.orqen.harness.notification.DENY"

        internal fun pendingIntent(context: Context, notice: RuntimeNotice, approved: Boolean, remember: Boolean = false): PendingIntent? {
            val request = notice.approval ?: return null
            if (remember && (!approved || !request.canRememberForProject)) return null
            if (approved && (Build.VERSION.SDK_INT < 31 ||
                    RuntimeNotificationPrivacy.directApprovalDetails(request) == null)) return null
            val id = Uri.Builder().scheme("orqen-approval").authority("runtime")
                .appendPath(notice.generation.toString()).appendPath(notice.projectId)
                .appendPath(notice.sessionId).appendPath(request.approvalId)
                .appendPath(RuntimeNotificationPrivacy.approvalFingerprint(request)).build()
            val intent = Intent(context, RuntimeNotificationApprovalReceiver::class.java)
                .setAction(if (remember) ALLOW_ALWAYS else if (approved) ALLOW else DENY).setData(id)
            return PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        }
    }
}
