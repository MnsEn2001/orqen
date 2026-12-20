package com.orqen.harness.voice

import com.orqen.harness.data.CheckpointFileEffect
import com.orqen.harness.runtime.ManagedProjectTools
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.nio.file.Path

/** Exact, recoverable edits by the current assistant, independent of the project's model. */
internal object AssistantDirectProjectTools {
    private val project = AssistantField("project_id", "Exact registered project ID.")
    private val path = AssistantField("path", "Relative path of one regular UTF-8 text file; never a directory.", 350)
    private val reason = AssistantField("reason", "Reason for the requested change.", 180)
    val tools = listOf(
        AssistantTool("project_request_deletion", "Request the owner-only existing whole-project deletion dialog. Never deletes anything; the owner must confirm exact project name and deletion keyword in the UI.", AssistantRisk.ORCHESTRATE, listOf(project, reason)),
        AssistantTool("project_write_file", "Directly create or replace a text file with this assistant's own model. Existing bytes must be recoverable; wait for other project work to finish.", AssistantRisk.CHANGE,
            listOf(project, path, reason, AssistantField("content", "Full new text, at most 5500 characters for this tool. Use project_edit_file for larger existing files. Omit for an empty file.", 5500, true)), 20_000),
        AssistantTool("project_edit_file", "Directly replace exactly one matching text fragment; file size can exceed the full-write tool input limit. Read the nearby lines first. Existing bytes are backed up. Not a build or runtime verification.", AssistantRisk.CHANGE,
            listOf(project, path, reason, AssistantField("old_text", "Exact unique original text.", 3000), AssistantField("new_text", "Replacement text. Omit to remove the fragment.", 3000, true)), 20_000),
        AssistantTool("project_delete_file", "Remove one regular text file only, after a verified recovery copy. Cannot delete directories or projects.", AssistantRisk.CHANGE,
            listOf(project, path, reason), 20_000),
        AssistantTool("project_post_message", "Post an attributed assistant update in an exact project chat without starting its AI. To delegate a task use project_start_task.", AssistantRisk.ORCHESTRATE,
            listOf(project, AssistantField("chat_id", "Exact existing chat ID."), AssistantField("message", "Message to post.", 4000)), 20_000),
    )
    val names = tools.map { it.name }.toSet()

    suspend fun execute(host: VoiceProjectRoute, name: String, args: JSONObject,
                        scope: AssistantExecutionScope?, canContinue: () -> Boolean): AssistantResult? {
        val tool = tools.firstOrNull { it.name == name } ?: return null
        if (scope == null || !scope.authorizes(name, args) || !tool.validate(args) || !canContinue())
            return AssistantResult("rejected", "Direct editing requires an exact live scope.")
        val binding = if (scope.scope == AssistantScope.PROJECT_ASSISTANT) scope.workspace
            else host.projectEvidenceBinding(args.getString("project_id"), args.optString("chat_id").takeIf { it.isNotBlank() })
        return if (binding == null) AssistantResult("rejected", "No exact registered workspace.")
            else host.directProjectMutation(scope, name, args, binding, canContinue)
    }

    fun applyFile(root: Path, name: String, args: JSONObject, backup: (CheckpointFileEffect) -> Boolean,
                  valid: () -> Boolean): AssistantResult {
        val tool = tools.firstOrNull { it.name == name && it.name !in setOf("project_post_message", "project_request_deletion") }
        if (tool == null || !tool.validate(args) || args.optString("path") == "." || !valid())
            return AssistantResult("rejected", "Invalid file operation or workspace changed.")
        return try {
            val files = ManagedProjectTools(root)
            val path = args.getString("path")
            val input = JSONObject(args.toString())
            if (name == "project_edit_file" && !input.has("new_text")) input.put("new_text", "")
            if (name == "project_write_file" && !input.has("content")) input.put("content", "")
            val action = files.prepare(name.removePrefix("project_"), input)
            val effect = action.fileEffect
            if (effect != null && effect.before != "missing" && !backup(effect))
                return AssistantResult("rejected", "No verified recovery copy. Original file unchanged.")
            if (!valid()) return AssistantResult("rejected", "Workspace or permission changed. No file was edited.")
            action.perform()
            val hash = files.fingerprintPath(path)
            if (effect != null && hash != effect.after) return AssistantResult("unknown", "File changed but final bytes were not verified.")
            AssistantResult("succeeded", JSONObject().put("project_id", args.getString("project_id"))
                .put("path", path).put("changed", effect != null).put("sha256", hash)
                .put("undo_available", effect != null && effect.before != "missing")
                .put("verification", "file bytes only; no build or test performed"))
        } catch (stop: CancellationException) { throw stop }
        catch (e: com.orqen.harness.runtime.ManagedExactEditFailure) { AssistantResult("rejected", e.message.orEmpty()) }
        catch (_: Exception) { AssistantResult("failed", "The exact file operation could not be verified. Inspect current files.") }
    }
}
