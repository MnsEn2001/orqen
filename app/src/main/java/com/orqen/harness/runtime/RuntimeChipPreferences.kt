package com.orqen.harness.runtime

import android.content.Context

/** Presentation-only choice. It cannot change the runtime or notification permissions. */
internal class RuntimeChipPreferences(context: Context) {
    internal val prefs = context.applicationContext.getSharedPreferences("runtime_chip", Context.MODE_PRIVATE)

    var showStatus: Boolean
        get() = prefs.getBoolean("show_activity_chip_v2", true)
        set(value) { prefs.edit().putBoolean("show_activity_chip_v2", value).apply() }
}
