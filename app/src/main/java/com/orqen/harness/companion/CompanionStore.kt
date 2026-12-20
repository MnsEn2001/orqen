package com.orqen.harness.companion

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException

/** Private, process-shared, atomically committed goal ledger. Corrupt state fails closed. */
internal class CompanionStore(private val file: AtomicFile) : CompanionLedger {
    private val initial = runCatching { read() }
    private val _goals = MutableStateFlow(initial.getOrDefault(emptyList()))
    override val goals = _goals.asStateFlow()
    override val readable = initial.isSuccess

    private fun read(): List<CompanionGoal> = try {
        val bytes = file.readFully()
        require(bytes.size <= 2_000_000)
        val obj = JSONObject(String(bytes, Charsets.UTF_8))
        require(obj.getInt("version") == 1)
        val rows = obj.getJSONArray("goals")
        require(rows.length() <= 100)
        (0 until rows.length()).map { CompanionGoal.read(rows.getJSONObject(it)) }.also {
            require(it.map(CompanionGoal::id).distinct().size == it.size)
        }
    } catch (missing: FileNotFoundException) {
        if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()) throw missing
        emptyList()
    }

    private fun commit(rows: List<CompanionGoal>): Boolean {
        if (!readable || rows.size > 100) return false
        return runCatching {
            check(file.baseFile.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
            val data = JSONObject().put("version", 1).put("goals", JSONArray(rows.map(CompanionGoal::json)))
                .toString().toByteArray(Charsets.UTF_8)
            require(data.size <= 2_000_000)
            val out = file.startWrite()
            try { out.write(data); file.finishWrite(out) }
            catch (error: Exception) { file.failWrite(out); throw error }
            _goals.value = rows
            true
        }.getOrDefault(false)
    }

    @Synchronized fun add(goal: CompanionGoal): Boolean {
        val rows = goals.value
        if (rows.any { it.id == goal.id }) return false
        return commit(rows + goal)
    }

    /** Compare-and-set prevents service/UI races and stale controls. */
    @Synchronized override fun replace(expected: CompanionGoal, next: CompanionGoal): Boolean {
        val rows = goals.value
        if (expected.id != next.id || rows.none { it == expected } || expected == next) return false
        return commit(rows.map { if (it.id == expected.id) next else it })
    }

    @Synchronized fun remove(goal: CompanionGoal): Boolean =
        goal.phase in setOf(GoalPhase.FINISHED_UNVERIFIED, GoalPhase.CANCELLED, GoalPhase.REVIEW) &&
            goals.value.contains(goal) && commit(goals.value.filterNot { it.id == goal.id })

    companion object {
        private var shared: CompanionStore? = null
        @Synchronized fun get(context: Context): CompanionStore = shared ?: CompanionStore(
            AtomicFile(File(context.applicationContext.noBackupFilesDir, "companion/goals-v1.json"))
        ).also { shared = it }
    }
}
