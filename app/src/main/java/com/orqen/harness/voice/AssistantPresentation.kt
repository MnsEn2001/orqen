package com.orqen.harness.voice

/** Fail closed on serialized tool text. It is neither a user reply nor an executable tool call. */
private val leakedToolMarkup = Regex(
    """(?i)[<＜]\s*(?:[/／]\s*)?[|｜]\s*(?:[/／]\s*)?(?:d\s*s\s*m\s*l\b|tool[_ -]?calls?\b|function[_ -]?calls?\b|invoke\b|parameter\b)|[<＜]\s*[/／]?\s*(?:tool_calls?|function_calls?)\b|^\s*(?:```(?:json)?\s*)?\{\s*"(?:tool_calls|function_call)"\s*:""",
)

internal fun hasLeakedToolMarkup(text: String): Boolean = leakedToolMarkup.containsMatchIn(text)

internal fun assistantPresentationText(text: String): String =
    if (hasLeakedToolMarkup(text)) "" else assistantSafeText(text).trim()

internal fun finishAssistantPresentation(
    content: String?, observedReceipt: String?, fallback: String, malformed: String,
): String {
    if (content != null && hasLeakedToolMarkup(content)) return observedReceipt ?: malformed
    return listOfNotNull(observedReceipt, content?.let(::assistantPresentationText)
        ?.takeIf(String::isNotBlank)?.take(5000)).distinct().joinToString("\n\n").ifBlank { fallback }
}

/** Keep technical detail in text; the speaker reads the result, not the syntax. */
internal fun spokenAssistantProse(text: String): String {
    val safe = assistantPresentationText(text)
    val fenced = Regex("""(?ms)^\s{0,3}(?:```|~~~)[^\n]*\n.*?(?:^\s{0,3}(?:```|~~~)[^\n]*(?:\n|$)|\z)""")
    val inline = Regex("""`[^`\n]*`""")
    val id = Regex("""(?i)\b[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\b""")
    val snippet = Regex("""(?m)^\s*(?:(?:fun|def|const|function|import|package)\s+[^\n]+|\$\s+[^\n]+)""")
    return safe.replace(fenced, "").replace(inline, "").replace(id, "").replace(snippet, "").trim()
}
