package com.orqen.harness.voice

import com.orqen.harness.cloud.ExistingGitHubRepositoryTarget
import java.text.Normalizer
import java.util.Locale

private fun projectKey(text: String): String = Normalizer.normalize(text.trim(), Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

internal val AssistantProject.workspaceRef: String? get() = slug?.let { "/workspace/$it" }

private fun AssistantProject.nameKeys(): Set<String> = listOfNotNull(
    name, repository?.substringAfter('/'),
).map(::projectKey).filter(String::isNotBlank).toSet()

/** Exact qualifiers override text search. An exact name or repo basename retains ALL matches. */
internal fun findAssistantProjects(projects: List<AssistantProject>, input: String): List<AssistantProject> {
    val query = projectKey(input)
    if (query.isBlank()) return projects
    val qualified = ExistingGitHubRepositoryTarget.parse(input)
    if (qualified != null) return projects.filter { it.repository.equals(qualified, ignoreCase = true) }
    if (query.startsWith("/workspace/") || projects.any { it.id.equals(query, true) })
        return projects.filter { it.workspaceRef.equals(query, true) || it.id.equals(query, true) }
    val exact = projects.filter { query in it.nameKeys() }
    if (exact.isNotEmpty()) return exact
    return projects.filter { candidate ->
        candidate.nameKeys().any { query in it } ||
            listOfNotNull(candidate.repository, candidate.slug).any { query in projectKey(it) }
    }
}

internal fun AssistantProject.directoryLabel(): String = listOfNotNull(
    assistantSafeText(name).take(100), repository?.let(::assistantSafeText), workspaceRef,
).joinToString(" · ")

private fun literalSelector(text: String, candidate: String): Boolean =
    Regex("(?<![A-Za-z0-9_./:-])" + Regex.escape(projectKey(candidate)) + "(?![A-Za-z0-9_./:-])")
        .containsMatchIn(projectKey(text))

/**
 * Duplicate names (including legacy aliases from GitHub) are never resolved by recency or by
 * the model's ID alone. The current user request must explicitly name a unique qualifier.
 */
internal fun duplicateProjectTargets(
    projects: List<AssistantProject>, targetId: String, userRequest: String,
): List<AssistantProject> {
    val target = projects.singleOrNull { it.id == targetId } ?: return emptyList()
    val keys = target.nameKeys()
    val peers = projects.filter { it.nameKeys().any(keys::contains) }
    if (peers.size < 2) return emptyList()
    return if (explicitDirectoryTarget(projects, userRequest) == targetId) emptyList() else peers
}

internal fun explicitDirectoryTarget(projects: List<AssistantProject>, userRequest: String): String? {
    val workspaceOrId = projects.filter { project ->
        listOfNotNull(project.workspaceRef, project.id).any { literalSelector(userRequest, it) }
    }
    // Explicit workspace/ID picks one import even when multiple installs share the same remote.
    if (workspaceOrId.isNotEmpty()) return workspaceOrId.singleOrNull()?.id
    return projects.singleOrNull { it.repository?.let { repo -> literalSelector(userRequest, repo) } == true }?.id
}

internal fun projectChoiceMessage(projects: List<AssistantProject>, thai: Boolean): String {
    val intro = if (thai) "เจอหลายโปรเจกต์ที่ชื่อซ้ำกันค่ะ เลือกด้วยชื่อรีโปแบบ owner/repo หรือระบุ /workspace/… ของตัวที่ต้องการ"
        else "Several projects share that name. Specify the exact owner/repo or /workspace/… to choose one."
    return (listOf(intro) + projects.take(6).map { "• ${it.directoryLabel()}" }).joinToString("\n")
}

private val localSearch = Regex(
    """^(?:(?:ช่วย|ขอ)\s*)?(?:ค้นหา|ค้น|หา|ดูว่าเจอ)\s*(?:โปรเจ(?:กต์|ก|ค(?:ต์)?)|โครงการ)\s*(?:(?:ชื่อว่า|ชื่อ|ที่ชื่อ)\s*)?(.+?)\s*(?:ให้หน่อย|หน่อย|ให้ที|ครับ|ค่ะ|คะ)?$|^(?:please\s+)?(?:find|search for|look up)\s+(?:the\s+)?project\s+(?:named\s+|called\s+)?(.+?)[?.]?$""",
    RegexOption.IGNORE_CASE,
)

internal fun localAssistantProjectSearch(input: String, projects: () -> List<AssistantProject>, thai: Boolean): String? {
    val match = localSearch.matchEntire(input.trim().takeIf { it.length <= 500 } ?: return null) ?: return null
    val query = match.groupValues.drop(1).firstOrNull(String::isNotBlank)?.trim()?.trim('"', '\'', '“', '”')
        ?.takeIf { it.isNotBlank() && it.length <= 160 } ?: return null
    // Do not swallow a compound instruction after the lookup.
    if (Regex("""(?:แล้วช่วย|แล้วให้|แล้วส่ง|แล้วแก้|\s(?:and then|and (?:edit|send|open|run))\s)""",
            RegexOption.IGNORE_CASE).containsMatchIn(query)) return null
    val matches = findAssistantProjects(projects(), query)
    return when (matches.size) {
        0 -> if (thai) "ไม่พบโปรเจกต์ชื่อ ${assistantSafeText(query)} ใน Orqen ค่ะ" else "No Orqen project matched ${assistantSafeText(query)}."
        1 -> if (thai) "เจอโปรเจกต์ ${matches.single().directoryLabel()} ค่ะ" else "Found ${matches.single().directoryLabel()}."
        else -> projectChoiceMessage(matches, thai)
    }
}
