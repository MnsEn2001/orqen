package com.orqen.harness.voice

import android.content.Context

/** Independent local opt-ins: extending mic standby does not authorize archive disclosure. */
internal object CallContinuityOptions {
    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("orqen_call_setup", Context.MODE_PRIVATE)

    fun extendedWake(context: Context) = prefs(context).getBoolean("extended_local_wake", false)
    fun priorContext(context: Context) = prefs(context).getBoolean("reuse_prior_call_context", false)
    fun saveExtendedWake(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("extended_local_wake", enabled).apply()
    }
    fun savePriorContext(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("reuse_prior_call_context", enabled).apply()
    }
}

internal fun canListenForExtendedWake(sdk: Int, optedIn: Boolean, foreground: Boolean,
    muted: Boolean, hasPermission: Boolean, audioAvailable: Boolean, callActive: Boolean): Boolean =
    sdk >= 33 && optedIn && foreground && !muted && hasPermission && audioAvailable && callActive
