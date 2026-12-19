package com.orqen.harness.ui

internal const val MAX_COMMIT_MESSAGE_LENGTH = 1000

/** The dialog sends exactly the same resolved text in either mode; blank manual text is never an automatic request. */
internal fun resolveGitCommitMessage(automatic: Boolean, suggestion: String, draft: String): String? =
    (if (automatic) suggestion else draft).trim().takeIf {
        it.isNotEmpty() && it.length <= MAX_COMMIT_MESSAGE_LENGTH && '\u0000' !in it
    }

/** Turn a project label from a ZIP/Git import into a single safe, bounded title. */
internal fun gitCommitProjectLabel(name: String): String = name
    .map { if (it.isWhitespace() || it.isISOControl()) ' ' else it }
    .joinToString("")
    .trim()
    .replace(Regex(" +"), " ")
    .take(120)
    .dropLastWhile(Char::isHighSurrogate)
    .trimEnd()
