package com.orqen.harness.ui

import com.orqen.harness.runtime.WorkspaceSurvey

/** A dirty worktree is not proof that this turn implemented anything. */
internal object ProjectAutoBuildIntent {
    private val explicitBuild = Regex(
        """^(?:(?:โอเค|ตกลง|ช่วย|กรุณา|ผมต้องการให้|อยากให้|ขอให้|จัดการ|please)\s*)*(?:(?:บิลด์|บิ้ว|บิวด์|บิ๊ว|บิว)\s*APK|(?:assemble|build|rebuild)\s+(?:an?\s+|the\s+)?(?:Android\s+)?APK\b)""",
        RegexOption.IGNORE_CASE,
    )

    private val planOnly = Regex("""^(?:ขอแผน|ขอคำแนะนำ|อธิบาย|please explain|why\b|how\b)""", RegexOption.IGNORE_CASE)

    private val noPublishing = Regex(
        """(?:ไม่ต้อง|ห้าม|อย่า|ไม่ให้)(?:\s*(?:ทำการ|สั่ง))?\s*(?:บิลด์|บิ้ว|บิวด์|พุช|อัปโหลด|push|build|ส่งขึ้น\s*GitHub)|\b(?:do not|don't|never|no)\s+(?:auto[- ]?)?(?:build|push|publish)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun allows(request: String, runtimePrompt: String, changedThisTurn: Boolean): Boolean {
        if (WorkspaceSurvey.READ_ONLY_MARKER in runtimePrompt || WorkspaceSurvey.isReadOnlyTurn(request) ||
            planOnly.containsMatchIn(request.trim()) || noPublishing.containsMatchIn(request)) return false
        // Explicit build can regenerate a previously saved app; other turns need an observed
        // file change and implementation intent. Previous unsynced files alone are insufficient.
        if (explicitBuild.containsMatchIn(request.trim()) && !request.contains('?') &&
            !Regex("ไหม|หรือเปล่า|ยังไง|อย่างไร").containsMatchIn(request)) return true
        // This helper is called only for a real successful execution, not a discussion response.
        // Natural edit requests and resumed operations do not always start with a command verb.
        return changedThisTurn
    }
}
