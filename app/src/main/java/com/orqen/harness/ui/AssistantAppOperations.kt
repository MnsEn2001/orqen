package com.orqen.harness.ui

import android.content.Context
import android.app.ActivityManager
import android.os.Build
import android.os.StatFs
import com.orqen.harness.intelligence.ContextLimitSettings
import com.orqen.harness.runtime.ManagedMcpServers
import com.orqen.harness.runtime.McpPresets
import com.orqen.harness.runtime.McpRemoteChecks
import com.orqen.harness.runtime.McpTestStatus
import com.orqen.harness.runtime.remoteCheckKey
import com.orqen.harness.ui.theme.AppThemeMode
import com.orqen.harness.voice.GLOBAL_CALL
import com.orqen.harness.voice.VoiceCallHistory
import com.orqen.harness.voice.VoiceChatOwner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import com.orqen.harness.runtime.REA_SKILL
import com.orqen.harness.runtime.SkillInstallManager
import com.orqen.harness.runtime.SkillInstallRequest
import com.orqen.harness.runtime.SkillLibrary
import com.orqen.harness.runtime.featuredSkills
import com.orqen.harness.runtime.redactSecrets
import com.orqen.harness.voice.AssistantAppCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

internal sealed interface AssistantDestination {
    data object Settings : AssistantDestination
    data class Skills(val query: String = "") : AssistantDestination
    data class Mcp(val preset: String? = null) : AssistantDestination
}

internal data class AssistantSkillReview(val request: SkillInstallRequest)

internal class AssistantAppOperations(
    private val context: Context,
    private val current: () -> AppUiState,
    private val readContext: () -> ContextLimitSettings,
    private val saveContext: (ContextLimitSettings) -> Unit,
    private val changeTheme: (AppThemeMode) -> Unit,
    private val projectHistoryOwners: () -> List<VoiceChatOwner>,
) {
    private val page = MutableStateFlow<AssistantDestination?>(null)
    val destination = page.asStateFlow()
    private val pendingInstall = MutableStateFlow<AssistantSkillReview?>(null)
    val skillReview = pendingInstall.asStateFlow()

    fun takeDestination(value: AssistantDestination) { if (page.value == value) page.value = null }

    fun decideSkill(review: AssistantSkillReview, accepted: Boolean) {
        if (pendingInstall.value != review) return
        pendingInstall.value = null
        if (accepted) {
            SkillInstallManager.getInstance(context).enqueue(review.request)
            page.value = AssistantDestination.Skills(review.request.displayName)
        }
    }

    private fun safe(value: String) = redactSecrets(value).lineSequence().firstOrNull().orEmpty().take(90)

    suspend fun run(command: AssistantAppCommand, thai: Boolean): String {
        fun say(th: String, en: String) = if (thai) th else en
        return when (command) {
            AssistantAppCommand.DeviceInfo -> withContext(Dispatchers.IO) {
                val manager = context.getSystemService(ActivityManager::class.java)
                val mem = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
                val disk = StatFs(context.filesDir.path)
                fun gib(bytes: Long) = "%.1f".format(java.util.Locale.ROOT, bytes / 1_073_741_824.0)
                val device = safe(Build.MODEL)
                val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
                say("$device ใช้ Android ${Build.VERSION.RELEASE} สถาปัตยกรรม $abi. แรม ${gib(mem.totalMem)} GB ว่าง ${gib(mem.availMem)} GB พื้นที่ที่แอปใช้ได้เหลือ ${gib(disk.availableBytes)} GB ค่ะ",
                    "$device, Android ${Build.VERSION.RELEASE}, $abi. RAM ${gib(mem.totalMem)} GB, ${gib(mem.availMem)} GB available; ${gib(disk.availableBytes)} GB storage available to the app.")
            }
            AssistantAppCommand.CallHistory -> {
                val owners = withContext(Dispatchers.IO) { projectHistoryOwners() }
                val main = VoiceCallHistory.countSaved(context, listOf(GLOBAL_CALL))
                val projects = VoiceCallHistory.countSaved(context, owners)
                say("ในเครื่องมีประวัติสายผู้ช่วย $main สาย และสายจากแชทโปรเจกต์ $projects สายค่ะ ดูแต่ละสายหรือเลือกออกได้จากแท็บประวัติการโทร",
                    "This device has $main assistant calls and $projects project-chat calls. Open Call history to review or delete an entry.")
            }
            is AssistantAppCommand.SetTheme -> {
                val mode = AppThemeMode.entries.firstOrNull { it.name == command.mode }
                    ?: return say("ไม่รู้จักธีมนั้นค่ะ", "That theme is unavailable.")
                changeTheme(mode)
                val shown = when (mode) {
                    AppThemeMode.DARK -> say("มืด", "dark")
                    AppThemeMode.LIGHT -> say("สว่าง", "light")
                    AppThemeMode.SYSTEM -> say("ตามระบบ", "system default")
                }
                say("ตั้งธีม Orqen เป็น $shown แล้วค่ะ", "Set the Orqen theme to $shown.")
            }
            is AssistantAppCommand.InspectSkill -> {
                val name = command.name.trim()
                val found = withContext(Dispatchers.IO) { SkillLibrary(context).installed().filter { it.name.equals(name, true) } }
                if (found.isEmpty()) say("ไม่พบสกิลนี้ในสกิลที่ติดตั้งค่ะ", "That skill is not installed.")
                else {
                    val info = found.take(8).joinToString("\n") { item ->
                        val owner = current().projects.singleOrNull { it.id == item.projectId }?.name ?: say("ระดับแอป", "App-wide")
                        "${safe(item.name)} · ${safe(owner)} · " + if (item.enabled) say("เปิดใช้", "enabled") else say("ปิดใช้", "disabled")
                    }
                    say("พบสกิลที่ติดตั้งดังนี้ค่ะ:\n$info", "Installed skill entries:\n$info")
                }
            }
            is AssistantAppCommand.TestMcp -> {
                val server = withContext(Dispatchers.IO) {
                    ManagedMcpServers(context).list().singleOrNull { it.name.equals(command.name.trim(), true) }
                } ?: return say("ไม่พบ MCP ชื่อนี้ ให้ใช้ชื่อจากรายการ MCP ในแอปค่ะ", "No saved MCP server has that exact name.")
                val checkKey = remoteCheckKey(server) ?: run {
                    page.value = AssistantDestination.Mcp()
                    return say("MCP นี้ต้องรันโปรแกรมบนเครื่อง ให้ยืนยันการรันในหน้า MCP ก่อนค่ะ",
                        "This MCP test runs a local executable. Confirm it in the MCP screen.")
                }
                McpRemoteChecks.start(context, server)
                val result = withTimeoutOrNull(32_000) {
                    McpRemoteChecks.states.first { map -> map[checkKey]?.let { it != McpTestStatus.Running } == true }[checkKey]
                }
                val name = safe(server.name)
                when (result) {
                    is McpTestStatus.Connected -> say("ทดสอบ MCP $name ผ่าน พบ ${result.report.tools.size} เครื่องมือและ ${result.report.resources.size} แหล่งข้อมูล ไม่ได้เรียกใช้เครื่องมือค่ะ",
                        "MCP $name connected: ${result.report.tools.size} tools and ${result.report.resources.size} resources. No tool was called.")
                    is McpTestStatus.Failed -> {
                        val code = result.httpCode?.let { " (HTTP $it)" }.orEmpty()
                        say("ทดสอบ MCP $name ไม่ผ่าน$code ตรวจรายละเอียดเพิ่มในหน้า MCP ได้ค่ะ", "MCP $name failed its connection check$code.")
                    }
                    McpTestStatus.Busy -> say("ตัวตรวจ MCP กำลังทดสอบรายการอื่นอยู่ค่ะ", "The MCP tester is busy checking other servers.")
                    else -> say("ยังไม่ได้ผลทดสอบ MCP $name ดูสถานะต่อในหน้า MCP ได้ค่ะ", "The MCP check has not returned. See its status in MCP settings.")
                }
            }
            AssistantAppCommand.OpenSettings -> {
                page.value = AssistantDestination.Settings
                say("เปิดหน้าตั้งค่าของ Orqen ให้แล้วค่ะ", "Opened Orqen settings.")
            }
            AssistantAppCommand.ReviewSettings -> {
                val ui = current()
                val limits = readContext()
                val compact = if (limits.autoCompact) say("เปิด", "on") else say("ปิด", "off")
                val window = limits.requestedWindowTokens().let { if (it > 0) it.toString() else say("ตามโมเดล", "model default") }
                val interval = limits.managedRunTokenLimit.let { if (it > 0) it.toString() else say("ค่าเริ่มต้น", "default") }
                say("ตอนนี้ใช้โมเดล ${safe(ui.provider.model)} ธีม ${safe(ui.themeMode.name)}. บริบท $window; ย่อบริบทอัตโนมัติ $compact; รอบย่อประวัติ Managed $interval โทเคนค่ะ",
                    "Current model: ${safe(ui.provider.model)}. Theme: ${safe(ui.themeMode.name)}. Context: $window; auto-compaction: $compact; Managed history cleanup interval: $interval tokens.")
            }
            AssistantAppCommand.OptimizeSettings -> {
                val old = readContext()
                val lowMemory = withContext(Dispatchers.IO) {
                    val manager = context.getSystemService(ActivityManager::class.java)
                    val mem = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
                    manager.isLowRamDevice || mem.totalMem in 1..(4L * 1024 * 1024 * 1024)
                }
                if (!old.autoCompact) saveContext(old.copy(autoCompact = true))
                val changes = if (!old.autoCompact) {
                    say("เปิดการย่อบริบทอัตโนมัติให้แล้วค่ะ", "I enabled automatic context compaction.")
                } else say("เปิดย่อบริบทอัตโนมัติอยู่แล้วค่ะ", "Automatic context compaction is already enabled.")
                val advice = if (lowMemory) say("เครื่องมีแรมค่อนข้างจำกัด แนะนำทำทีละงานแทนเปิดหลายเอเจนต์",
                    "This is a lower-memory device; I’d use one task at a time instead of several agents.")
                    else say("ไม่ได้เปลี่ยนโมเดล เพดานโทเคน หรือสิทธิ์", "I left model, token limits and permissions unchanged.")
                "$changes $advice"
            }
            AssistantAppCommand.ListSkills -> {
                val installed = withContext(Dispatchers.IO) { SkillLibrary(context).installed().filter { it.projectId == null }.map { safe(it.name) }.distinct() }
                val names = installed.take(12).joinToString(", ")
                if (installed.isEmpty()) say("ยังไม่มีสกิลที่ติดตั้งระดับแอปค่ะ", "There are no app-wide installed skills.")
                else say("สกิลระดับแอป ${installed.size} ตัว: $names", "${installed.size} installed app-wide skills: $names")
            }
            AssistantAppCommand.ListMcp -> {
                val servers = withContext(Dispatchers.IO) { ManagedMcpServers(context).list() }
                val names = servers.take(12).joinToString(", ") { server ->
                    val status = remoteCheckKey(server)?.let { McpRemoteChecks.states.value[it] }
                    val label = when (status) {
                        is McpTestStatus.Connected -> say("ผลล่าสุดเชื่อมได้", "last check passed")
                        is McpTestStatus.Failed -> say("ผลล่าสุดไม่ผ่าน", "last check failed")
                        McpTestStatus.Running -> say("กำลังทดสอบ", "testing")
                        else -> say("ยังไม่ทราบผล", "not checked")
                    }
                    "${safe(server.name)} ($label)"
                }
                if (servers.isEmpty()) say("ยังไม่มี MCP ที่บันทึกใน Orqen ค่ะ", "No MCP servers are configured in Orqen.")
                else say("บันทึก MCP ไว้ ${servers.size} ตัว: $names. ถ้าต้องการตรวจสด ให้สั่ง ทดสอบ MCP ตามด้วยชื่อค่ะ",
                    "${servers.size} configured MCP servers: $names. Say Test MCP followed by its name to run a fresh check.")
            }
            is AssistantAppCommand.InstallSkill -> {
                val match = featuredSkills.filter {
                    it.name.equals(command.name, true) || it.title.equals(command.name, true)
                }.distinctBy { it.name }.singleOrNull()
                if (match == null) {
                    page.value = AssistantDestination.Skills(command.name)
                    say("เปิดหน้าสกิลให้เลือกแหล่งที่มาก่อนค่ะ ยังไม่ได้ติดตั้งอะไร",
                        "Opened Skills to review the source. Nothing has been installed.")
                } else {
                    val installed = withContext(Dispatchers.IO) { SkillLibrary(context).installed().any {
                        it.projectId == null && it.name.equals(match.name, true)
                    } }
                    if (installed) say("${match.title} ติดตั้งระดับแอปอยู่แล้วค่ะ", "${match.title} is already installed app-wide.")
                    else {
                        val request = if (match.name == REA_SKILL) SkillInstallRequest.Rea(match.url, match.title)
                            else SkillInstallRequest.GitHub(match.url, match.name, match.title)
                        if (pendingInstall.value == null) pendingInstall.value = AssistantSkillReview(request)
                        say("ตรวจแหล่งที่มาแล้วกดยืนยันจากหน้าจอก่อนเริ่มติดตั้งค่ะ",
                            "Review the source and confirm on screen to start installing.")
                    }
                }
            }
            is AssistantAppCommand.ConfigureMcp -> {
                val preset = McpPresets.ALL.singleOrNull { it.name.equals(command.name.trim(), true) }
                page.value = AssistantDestination.Mcp(preset?.name)
                if (preset == null) say("เปิดหน้า MCP ให้กรอกหรือนำเข้าการตั้งค่าแล้วค่ะ ยังไม่ได้เชื่อมต่อ",
                    "Opened MCP settings to enter or import a server. No connection was made.")
                else say("เตรียมแบบฟอร์ม MCP ${preset.name} แล้วค่ะ ตรวจปลายทางและกรอกสิทธิ์ในหน้าจอก่อนบันทึก",
                    "Prepared the ${preset.name} MCP form. Review its destination and enter credentials on screen before saving.")
            }
        }
    }
}
