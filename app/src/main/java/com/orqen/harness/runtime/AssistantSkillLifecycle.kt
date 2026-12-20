package com.orqen.harness.runtime

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject

/** App-wide registry; no model-selected paths, URLs, source bytes, or execution. */
internal object AssistantSkillLifecycle {
    fun search(query: String): JSONArray {
        val term = query.trim().take(120)
        return JSONArray(featuredSkills.filter {
            term.isEmpty() || listOf(it.name, it.title, it.publisher, it.description).any { text ->
                text.contains(term, ignoreCase = true)
            }
        }.map {
            JSONObject().put("name", it.name).put("title", it.title)
                .put("publisher", it.publisher).put("description", it.description)
                .put("runtime_requirement", it.requirement ?: JSONObject.NULL)
                .put("catalog", "orqen_featured")
        })
    }

    suspend fun installFeatured(context: Context, name: String, allowed: () -> Boolean): JSONObject? = withContext(Dispatchers.IO) {
        val entry = featuredSkills.singleOrNull { it.name.equals(name, true) } ?: return@withContext null
        if (!allowed()) return@withContext null
        if (SkillLibrary(context).installed().any { it.projectId == null && it.name.equals(entry.name, true) })
            return@withContext JSONObject().put("name", entry.name).put("state", "already_installed")
        val request = if (entry.name == REA_SKILL) SkillInstallRequest.Rea(entry.url, entry.title)
            else SkillInstallRequest.GitHub(entry.url, entry.name, entry.title)
        coroutineContext.ensureActive()
        if (!allowed()) return@withContext null
        val job = SkillInstallManager.getInstance(context).enqueue(request)
        JSONObject().put("name", entry.name).put("job_id", job.id).put("state", job.state.storageId)
            .put("note", "Installation queued; use install status and verify before claiming success.")
    }

    suspend fun setEnabled(context: Context, name: String, enabled: Boolean): JSONObject? = withContext(Dispatchers.IO) {
        val library = SkillLibrary(context.applicationContext)
        val saved = library.configureEnabledByName(name, enabled) ?: return@withContext null
        SkillInstallManager.getInstance(context).notifyLibraryChanged()
        JSONObject().put("name", saved.name).put("enabled", saved.enabled)
            .put("project_scoped", saved.projectId != null)
    }

    suspend fun verify(context: Context, name: String): JSONObject? = withContext(Dispatchers.IO) {
        val library = SkillLibrary(context.applicationContext)
        val snapshot = library.verifyAppSkill(name) ?: return@withContext null
        val candidate = library.reviewedFeaturedUpdate(name, snapshot.revision)
        JSONObject().put("name", name).put("enabled", snapshot.skill.enabled)
            .put("revision", snapshot.revision).put("file_count", snapshot.fileCount)
            .put("featured_update_available", candidate != null)
            .put("note", "Verified local package readability only. Fingerprint does not prove publisher identity, safety, or runtime compatibility.")
    }

    fun installStatus(context: Context, name: String): JSONObject? {
        val job = SkillInstallManager.getInstance(context).jobs.value.lastOrNull {
            it.projectId == null && (it.installedSkillName == name || it.displayName == name ||
                featuredSkills.any { candidate -> candidate.name == name && candidate.title == it.displayName })
        } ?: return null
        return JSONObject().put("name", name).put("job_id", job.id)
            .put("state", job.state.storageId)
            .put("action", if (job.dedupKey.startsWith("featured-update:")) "pinned_update" else "install")
            .put("note", "Historical installer status, not present availability. Verify the currently installed revision separately.")
    }

    suspend fun uninstall(context: Context, name: String, revision: String): JSONObject? = withContext(Dispatchers.IO) {
        if (!SkillLibrary(context.applicationContext).uninstallReviewed(name, revision) {
            coroutineContext.ensureActive()
        }) return@withContext null
        SkillInstallManager.getInstance(context).notifyLibraryChanged()
        JSONObject().put("name", name).put("removed_from_library", true)
            .put("note", "Already-running sessions may retain their private snapshot until they end.")
    }

    suspend fun update(context: Context, name: String, revision: String): JSONObject? = withContext(Dispatchers.IO) {
        val entry = SkillLibrary(context.applicationContext).reviewedFeaturedUpdate(name, revision)
            ?: return@withContext null
        coroutineContext.ensureActive()
        val job = SkillInstallManager.getInstance(context)
            .enqueue(SkillInstallRequest.FeaturedUpdate(entry.url, name, revision))
        JSONObject().put("name", name).put("job_id", job.id).put("state", job.state.storageId)
            .put("note", "Queued the reviewed pinned update. The new version is disabled until separately enabled. Check skills_install_status for completion.")
    }
}
