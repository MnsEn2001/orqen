package com.orqen.harness.ui

import android.content.Context
import com.orqen.harness.model.ActivityItem
import java.security.MessageDigest

internal enum class ActivityUiStatus { RUNNING, PENDING, SUCCEEDED, FAILED, APPROVAL, RETRYING, CANCELLED, INTERRUPTED, RECORDED }

internal fun ActivityItem.timelineStatus(running: Boolean): ActivityUiStatus {
    if (executionSucceeded == false) return ActivityUiStatus.FAILED
    if (executionSucceeded == true) return ActivityUiStatus.SUCCEEDED
    val name = title.trim().lowercase()
    if (ActivityPhasePolicy.classify(title, detail, isCommand) == ActivityPhaseKind.STOPPED ||
        name.startsWith("interrupt") || name.startsWith("ถูกขัดจังหวะ"))
        return ActivityUiStatus.INTERRUPTED
    if (name.contains("cancelled") || name.contains("canceled") || name.startsWith("ยกเลิก"))
        return ActivityUiStatus.CANCELLED
    if (!isComplete && running && (name.contains("waiting for approval") || name.contains("รอการอนุมัติ")))
        return ActivityUiStatus.APPROVAL
    if (!isComplete && running && (name.startsWith("retry") || name.startsWith("กำลังลองใหม่")))
        return ActivityUiStatus.RETRYING
    if (!isComplete && running) return if (name.startsWith("pending") || name.startsWith("รอคิว"))
        ActivityUiStatus.PENDING else ActivityUiStatus.RUNNING
    // Do not assign a success icon to plans, logs, inferred completions, or an old unknown outcome.
    return ActivityUiStatus.RECORDED
}

internal object ActivityTimelineExpansion {
    private const val PREFS = "activity_timeline_expansion"
    private const val MAX_ENTRIES = 400

    internal fun key(scope: String, run: String): String = MessageDigest.getInstance("SHA-256")
        .digest("${scope.length}:$scope$run".toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    fun get(context: Context, key: String): Boolean? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getString(key, null)?.substringAfter(':')?.toBooleanStrictOrNull()

    fun set(context: Context, key: String, open: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // This is presentation state only, not a transcript or a runtime cursor.
        val editor = prefs.edit().putString(key, "${System.currentTimeMillis()}:$open")
        prefs.all.entries.asSequence().filter { it.key != key }
            .sortedByDescending { (it.value as? String)?.substringBefore(':')?.toLongOrNull() ?: 0L }
            .drop(MAX_ENTRIES - 1).forEach { editor.remove(it.key) }
        editor.apply()
    }
}

internal fun activityMessageId(session: String?, startedAt: Long?, previousSegments: Int): String? =
    session?.takeIf(String::isNotBlank)?.let { id ->
        startedAt?.let { "work:$id:$it:$previousSegments" }
    }
