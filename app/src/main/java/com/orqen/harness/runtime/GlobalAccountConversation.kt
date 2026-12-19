package com.orqen.harness.runtime

import android.content.Context
import com.orqen.harness.data.ApiKeyVault
import com.orqen.harness.data.forProvider
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.isAntigravityRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.util.UUID

/**
 * Account model transport. The CLI itself is always tool-free and cannot execute Orqen proposals.
 * Never mount a project, provide an Orqen bridge, resume a CLI conversation, or enable CLI tools.
 */
internal object GlobalAccountConversation {
    private val lease = Mutex()
    private const val MAX_OUTPUT = 512 * 1024L
    private val agentIdPattern = Regex("orqen-dialog-[a-f0-9]{32}")
    private val modelPattern = Regex("[a-zA-Z0-9][a-zA-Z0-9._:+/@-]{0,199}")

    suspend fun reply(context: Context, profile: ProviderProfile, prompt: String, proposeTools: Boolean = false): String? =
        withContext(Dispatchers.IO) {
            if ((!profile.isAntigravityRoute && profile.kind != ProviderKind.CLAUDE) ||
                !modelPattern.matches(profile.model) || prompt.length > (if (proposeTools) AccountToolExchange.MAX_PROMPT_CHARS else 12_000) || !lease.tryLock()) return@withContext null
            try {
                withTimeoutOrNull(85_000) {
                    val installer = RuntimeInstaller(context)
                    val isAgy = profile.isAntigravityRoute
                    val agent = if (isAgy) AgentKind.ANTIGRAVITY else AgentKind.CLAUDE_CODE
                    if (!installer.isAgentInstalled(agent) ||
                        isAgy && installer.installedAgentVersions()[agent] != RuntimeInstaller.AGY_MINIMUM_VERSION)
                        return@withTimeoutOrNull null
                    val runtime = installer.installedRuntime()
                    val work = Files.createTempDirectory(context.cacheDir.toPath(), "orqen-dialog-").toFile()
                    try {
                        val maxReply = if (proposeTools) AccountToolExchange.MAX_REPLY_CHARS else 5000
                        if (isAgy) return@withTimeoutOrNull antigravity(installer, runtime, work, profile.model, prompt, proposeTools, maxReply)
                        val token = ApiKeyVault(context).forProvider(profile)?.takeIf(String::isNotBlank)
                            ?: return@withTimeoutOrNull null
                        val launch = RuntimeLaunchConfigBuilder.build(profile, authToken = token)
                        val result = process(installer, runtime, work, claudeCommand(launch.executable, profile.model),
                            launch.environment, prompt)
                        result?.lineSequence()?.mapNotNull { line ->
                            runCatching { JSONObject(line) }.getOrNull()?.takeIf { it.optString("type") == "result" }
                        }?.lastOrNull()?.takeUnless { it.optBoolean("is_error") || it.optInt("num_turns", 1) != 1 }
                            ?.optString("result")?.takeIf { it.isNotBlank() && it.length <= maxReply }
                    } finally {
                        work.deleteRecursively()
                    }
                }
            } finally {
                lease.unlock()
            }
        }

    private suspend fun antigravity(installer: RuntimeInstaller, runtime: InstalledRuntime, work: File,
                                    model: String, prompt: String, proposeTools: Boolean, maxReply: Int): String? {
        // v1.5.31's "agy agents" loads global custom agents; never change the user's settings.json.
        // The unpredictable name and CREATE_NEW prevent reusing or overwriting a saved agent.
        val dir = File(runtime.rootfs.canonicalFile, "root/.gemini/config/agents")
        if (dir.canonicalFile != dir) return null
        dir.mkdirs()
        if (!dir.isDirectory || dir.canonicalFile != dir) return null
        val name = "orqen-dialog-" + UUID.randomUUID().toString().replace("-", "")
        val config = File(dir, "$name.md")
        Files.write(config.toPath(), antigravityAgent(name, proposeTools).toByteArray(Charsets.UTF_8), java.nio.file.StandardOpenOption.CREATE_NEW)
        try {
            val found = process(installer, runtime, work, listOf(RuntimeInstaller.AGY_GUEST_PATH, "agents"))
            if (found?.lineSequence()?.count { it.trim() == name } != 1) return null
            val input = JSONObject().put("event", "user").put("message", JSONObject().put("content", prompt))
            val output = process(installer, runtime, work, antigravityCommand(name, model), input = input.toString() + "\n", stopOnAgyResult = true)
            return output?.let { antigravityResult(it, maxReply) }
        } finally {
            config.delete()
        }
    }

    private suspend fun process(
        installer: RuntimeInstaller, runtime: InstalledRuntime, work: File, args: List<String>,
        env: Map<String, String> = emptyMap(), input: String = "", stopOnAgyResult: Boolean = false,
    ): String? {
        val output = File(work, "output")
        output.delete()
        val workspace = File(work, "workspace").apply { mkdirs() }
        val child = installer.process(runtime.proot, runtime.rootfs, workspace, env, args,
            guestWorkspacePath = "/workspace/orqen-dialogue", emulateHardLinks = false, outputFile = output,
            prepareAgentWorkspace = false, bindAgentBridge = false)
        try {
            child.outputStream.use { if (input.isNotEmpty()) it.write(input.toByteArray(Charsets.UTF_8)) }
            var lastSize = -1L
            while (child.isAlive) {
                val size = output.length()
                if (size > MAX_OUTPUT) return null
                if (stopOnAgyResult && size > 0L && size != lastSize) {
                    val snapshot = output.readText()
                    // stream-json may keep the CLI input loop alive after the terminal event.
                    if (snapshot.endsWith('\n') && snapshot.lineSequence().any {
                            AntigravityEventParser.parse(it) is AntigravityParsedEvent.Result
                        }) return snapshot
                    lastSize = size
                }
                delay(100)
            }
            return if (child.exitValue() == 0 && output.length() in 1..MAX_OUTPUT) output.readText() else null
        } finally {
            runCatching { child.destroy() }
            runCatching { if (child.isAlive) child.destroyForcibly() }
            output.delete()
        }
    }

    internal fun antigravityAgent(name: String, proposeTools: Boolean = false): String {
        require(agentIdPattern.matches(name))
        return """
            ---
            name: $name
            description: Orqen standalone conversational assistant without external tools
            tools: []
            excludeDefaultComponents: true
            mainAgent: true
            subagent: false
            commandExecutionPolicy: "off"
            inheritMcp: false
            inheritCustomizations: false
            ---
            ${if (proposeTools) "Produce the exact JSON protocol requested by the host. You may propose Orqen actions, but you cannot execute them. Do not claim completion without a host tool receipt."
            else "Respond conversationally in the user's language. You have no app, workspace, browser or device actions. Never claim to have executed any action."}
        """.trimIndent()
    }

    internal fun antigravityCommand(name: String, model: String): List<String> {
        require(agentIdPattern.matches(name) && modelPattern.matches(model))
        return listOf(RuntimeInstaller.AGY_GUEST_PATH, "--agent", name, "--model", model,
            "--new-project", "--mode", "plan", "--disable-slash-commands",
            "--input-format", "stream-json", "--output-format", "stream-json", "--print-timeout", "65s",
            "--settings", """{"toolPermission":"strict","allowNonWorkspaceAccess":false}""")
    }

    internal fun claudeCommand(executable: String, model: String): List<String> {
        require(modelPattern.matches(model))
        return listOf(executable, "-p", "--output-format", "json", "--max-turns", "1",
            "--tools", "", "--disable-slash-commands", "--no-session-persistence",
            "--setting-sources", "", "--strict-mcp-config", "--mcp-config", """{"mcpServers":{}}""",
            "--model", model)
    }

    internal fun antigravityResult(output: String, maxReply: Int = 5000): String? {
        var answer: String? = null
        for (line in output.lineSequence()) when (val event = AntigravityEventParser.parse(line)) {
            is AntigravityParsedEvent.ToolStarted, is AntigravityParsedEvent.ToolCompleted -> return null
            is AntigravityParsedEvent.Result -> {
                if (!event.status.equals("SUCCESS", true)) return null
                if (answer != null) return null
                answer = event.response?.trim()?.takeIf { it.isNotBlank() && it.length <= maxReply } ?: return null
            }
            else -> Unit // never display internal step deltas
        }
        return answer
    }
}
