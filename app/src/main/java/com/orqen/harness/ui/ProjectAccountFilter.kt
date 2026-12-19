package com.orqen.harness.ui

import com.orqen.harness.cloud.GitHubAccounts
import com.orqen.harness.model.Project
import java.util.Locale

/** Derived from persisted per-project bindings, never from the currently active login. */
internal class ProjectAccountFilter(
    private val projects: List<Project>,
    private val bindings: Map<String, String>,
    savedAccounts: List<String>,
) {
    data class Bucket(val key: String, val login: String?, val count: Int)

    enum class Order { RECENT, OLDEST, NAME }

    val allCount: Int get() = projects.size
    val buckets: List<Bucket> = run {
        val byAccount = projects.groupingBy { keyFor(it) }.eachCount()
        val accounts = (savedAccounts + projects.mapNotNull { bindings[it.id] })
            .filter(GitHubAccounts::valid)
            .distinctBy(::normalize)
            .sortedBy(::normalize)
        accounts.map { login ->
            val key = normalize(login)
            Bucket(key, login, byAccount.getOrDefault(key, 0))
        } + Bucket(UNASSIGNED, null, byAccount.getOrDefault(UNASSIGNED, 0))
    }

    private fun keyFor(project: Project): String =
        bindings[project.id]?.takeIf(GitHubAccounts::valid)?.let(::normalize) ?: UNASSIGNED

    fun visible(accountKey: String?, order: Order): List<Project> {
        val matching = if (accountKey == null) projects else projects.filter { keyFor(it) == accountKey }
        return when (order) {
            Order.RECENT -> matching.sortedByDescending(Project::updatedAtMillis)
            Order.OLDEST -> matching.sortedBy(Project::updatedAtMillis)
            Order.NAME -> matching.sortedBy { normalize(it.name) }
        }
    }

    companion object {
        private const val UNASSIGNED = ":unassigned:"
        private fun normalize(value: String): String = value.lowercase(Locale.ROOT)
    }
}
