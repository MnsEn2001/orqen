package com.orqen.harness.cloud

import com.orqen.harness.model.RuntimeEvent

/** The repair round may propose edits, but only actual local changes allow another CI run. */
internal class BuildRepairEvidence {
    @Volatile
    var sessionId: String? = null
        private set
    private var changed = false
    private var touchedBuildControls = false
    private var finished = false

    @Synchronized
    fun observe(event: RuntimeEvent): Boolean? {
        if (finished) return null
        if (sessionId == null && event is RuntimeEvent.SessionStarted) {
            sessionId = event.sessionId
        }
        if (sessionId == null || event.sessionId != sessionId) return null
        return when (event) {
            is RuntimeEvent.FilesChanged -> {
                for (path in event.paths) {
                    val value = path.removePrefix("./")
                    if (value.startsWith("/") || value.split('/').any {
                            it in setOf("..", ".orqen", ".github", ".git", ".gradle", "build", "apk")
                        } || value.endsWith(".jks", true) || value.endsWith(".keystore", true)
                    ) touchedBuildControls = true
                    else if (value.isNotBlank()) changed = true
                }
                null
            }
            is RuntimeEvent.SessionCompleted -> {
                finished = true
                changed && !touchedBuildControls
            }
            is RuntimeEvent.SessionFailed -> {
                finished = true
                false
            }
            else -> null
        }
    }
}
