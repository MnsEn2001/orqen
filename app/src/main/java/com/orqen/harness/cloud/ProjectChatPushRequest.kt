package com.orqen.harness.cloud

/**
 * Only a fresh, standalone owner message may open the existing destination review.
 * Never read this from a model reply, tool arguments, an attachment, or resumed history.
 */
internal data class ProjectChatPushRequest(val branch: String?) {
    fun matchesBranch(actual: String): Boolean = branch == null || branch == actual

    companion object {
        private const val BRANCH = "(?:main|master|develop)"
        private val thai = Regex("(?:ช่วย\\s*)?(?:push|พุช|พูช)\\s*(?:ขึ้น\\s*)?(?:git(?:hub)?\\s*)?(?:($BRANCH)\\s*)?(?:ให้หน่อย|ให้ที|เลย)?\\s*(?:ครับ|ค่ะ)?", RegexOption.IGNORE_CASE)
        private val english = Regex("(?:please )?push(?: (?:to )?(?:origin|github|git))?(?: (?:to )?($BRANCH))?(?: please)?", RegexOption.IGNORE_CASE)

        fun fromOwnerText(text: String): ProjectChatPushRequest? {
            if (text.length !in 1..120 || text.any(Char::isISOControl)) return null
            val cleaned = text.trim().replace(Regex(" +"), " ")
            val match = english.matchEntire(cleaned) ?: thai.matchEntire(cleaned) ?: return null
            return ProjectChatPushRequest(match.groups[1]?.value?.lowercase(java.util.Locale.ROOT))
        }
    }
}
