package com.orqen.harness.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.orqen.harness.companion.*
import com.orqen.harness.voice.VoiceProjectRoute
import com.orqen.harness.voice.assistantHasSecretText
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CompanionScreen(host: VoiceProjectRoute, onBack: () -> Unit) {
    val context = LocalContext.current
    val thai = Locale.getDefault().language == "th"
    fun say(th: String, en: String) = if (thai) th else en
    val store = remember(context.applicationContext) { CompanionStore.get(context) }
    val goals by store.goals.collectAsState()
    var create by rememberSaveable { mutableStateOf(false) }
    var memory by rememberSaveable { mutableStateOf(false) }
    var info by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf<CompanionGoal?>(null) }
    var mode by rememberSaveable { mutableStateOf(GoalMode.REMINDER.name) }
    var title by rememberSaveable { mutableStateOf("") }
    var instruction by rememberSaveable { mutableStateOf("") }
    var delay by rememberSaveable { mutableStateOf("0") }
    var repeat by rememberSaveable { mutableStateOf("0") }
    var maxRuns by rememberSaveable { mutableStateOf("1") }
    var projectId by rememberSaveable { mutableStateOf("") }
    var chatId by rememberSaveable { mutableStateOf("") }
    val projects = if (create) host.projects() else emptyList()
    val project = projects.singleOrNull { it.id == projectId }
    val chats = project?.let { host.projectDetails(it.id)?.optJSONArray("chats") }
    val workChats = if (chats == null) emptyList() else (0 until chats.length()).mapNotNull { i ->
        chats.optJSONObject(i)?.takeIf { it.optString("mode") == "work" }?.let {
            it.optString("id") to it.optString("title").ifBlank { it.optString("id") }
        }
    }
    val target = if (mode == GoalMode.PROJECT_WORK.name && projectId.isNotBlank() && chatId.isNotBlank())
        host.companionTarget(projectId, chatId) else null

    fun back() {
        when {
            memory -> memory = false
            create -> create = false
            else -> onBack()
        }
    }
    BackHandler { back() }
    Scaffold(topBar = {
        TopAppBar(title = { Text(if (memory) say("ความจำ", "Memory") else say("ผู้ช่วยส่วนตัว", "Companion")) },
            navigationIcon = { IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, say("ย้อนกลับ", "Back")) } },
            actions = { if (!memory && !create) TextButton(onClick = { memory = true }) { Text(say("ความจำ", "Memory")) } })
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (memory) item { CentralMemorySettings() }
            else {
                item {
                    Text(say("เป้าหมายและงานตามเวลา", "Goals & scheduled work"), style = MaterialTheme.typography.titleLarge)
                    Text(say("งานโปรเจกต์จะเริ่มเมื่อ Orqen เปิดโฮสต์ที่เข้ากันได้ ส่วนการเตือนทำงานตามข้อจำกัด Android",
                        "Project tasks start when a compatible Orqen host is attached. Reminders are subject to Android timing and notification limits."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!store.readable) item { Text(say("อ่านข้อมูลเป้าหมายไม่ได้ จึงหยุดการทำงานเพื่อป้องกันข้อมูลสูญหาย",
                    "Goal storage could not be read. Execution is disabled to prevent data loss."), color = MaterialTheme.colorScheme.error) }
                if (!create) item {
                    Button(onClick = { create = true; info = "" }, enabled = store.readable, modifier = Modifier.fillMaxWidth()) {
                        Text(say("เพิ่มเป้าหมาย", "New goal"))
                    }
                    if (goals.isEmpty()) Text(say("ยังไม่มีเป้าหมาย", "No goals yet"), style = MaterialTheme.typography.bodyMedium)
                }
                if (create) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = mode == GoalMode.REMINDER.name, onClick = { mode = GoalMode.REMINDER.name },
                                label = { Text(say("เตือนความจำ", "Reminder")) })
                            FilterChip(selected = mode == GoalMode.PROJECT_WORK.name, onClick = { mode = GoalMode.PROJECT_WORK.name },
                                label = { Text(say("งานโปรเจกต์", "Project task")) })
                        }
                        FilterChip(selected = mode == GoalMode.PROJECT_MONITOR.name, onClick = { mode = GoalMode.PROJECT_MONITOR.name },
                            label = { Text(say("ติดตามสถานะโปรเจกต์", "Monitor project")) })
                        OutlinedTextField(value = title, onValueChange = { title = it.take(100) },
                            label = { Text(say("ชื่อเป้าหมาย", "Goal title")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = instruction, onValueChange = { instruction = it.take(3000) },
                            label = { Text(say("สิ่งที่ต้องทำ", "Task instruction")) }, minLines = 3, modifier = Modifier.fillMaxWidth())
                        if (mode != GoalMode.REMINDER.name) {
                            CompanionSelect(project?.name ?: say("เลือกโปรเจกต์", "Select project"),
                                projects.map { it.id to it.name }) { projectId = it; chatId = "" }
                            if (mode == GoalMode.PROJECT_WORK.name) {
                            CompanionSelect(workChats.singleOrNull { it.first == chatId }?.second ?: say("เลือกแชท Work", "Select Work chat"), workChats) { chatId = it }
                            Text(target?.label ?: say("ต้องเลือก Provider แบบ Managed API ของโปรเจกต์และสิทธิ์ที่รองรับก่อน",
                                "Select a configured Managed API provider and compatible project access first."),
                                style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        OutlinedTextField(delay, { delay = it.filter(Char::isDigit).take(5) }, label = {
                            Text(say("เริ่มหลังจาก (นาที)", "Start in minutes"))
                        }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(repeat, { repeat = it.filter(Char::isDigit).take(5); if (repeat == "0") maxRuns = "1" },
                            label = { Text(say("ทำซ้ำทุกกี่นาที (0 = ครั้งเดียว)", "Repeat minutes (0 = once)")) },
                            singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(maxRuns, { maxRuns = it.filter(Char::isDigit).take(2) },
                            label = { Text(say("จำนวนครั้งสูงสุด (1–30)", "Maximum runs (1–30)")) },
                            singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(onClick = {
                            val goal = if (assistantHasSecretText(title) || assistantHasSecretText(instruction)) null
                                else CompanionGoal.new(title, instruction, GoalMode.valueOf(mode), System.currentTimeMillis(),
                                    (delay.toLongOrNull() ?: -1) * 60_000, (repeat.toLongOrNull() ?: -1) * 60_000,
                                    maxRuns.toIntOrNull() ?: 0, target?.projectId ?: if (mode == GoalMode.PROJECT_MONITOR.name) project?.id.orEmpty() else "",
                                    target?.chatId.orEmpty(), target?.grant.orEmpty())
                            if (goal != null) confirm = goal
                            else info = say("ข้อมูลไม่ครบ เวลาไม่ถูกต้อง หรือเส้นทางงานไม่รองรับ (ทำซ้ำขั้นต่ำ 15 นาที)",
                                "Check details, schedule, and provider; repeat interval must be at least 15 minutes.")
                        }, modifier = Modifier.fillMaxWidth()) { Text(say("ตรวจสอบและบันทึก", "Review & save")) }
                    }
                }
                if (info.isNotBlank()) item { Text(info, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(goals.asReversed(), key = { it.id }) { goal ->
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(goal.title, style = MaterialTheme.typography.titleMedium)
                            val phase = when (goal.phase) {
                                GoalPhase.WAITING -> if (goal.due(System.currentTimeMillis())) say("ถึงเวลาแล้ว", "Due") else say("รอตามเวลา", "Scheduled")
                                GoalPhase.CLAIMING, GoalPhase.QUEUED -> say("เข้าคิว", "Queued")
                                GoalPhase.RUNNING -> say("ส่งให้ Agent แล้ว", "Admitted to agent")
                                GoalPhase.REVIEW -> say("ต้องตรวจสอบ", "Needs review")
                                GoalPhase.CANCELLED -> say("ยกเลิกแล้ว", "Cancelled")
                                GoalPhase.FINISHED_UNVERIFIED -> if (goal.mode == GoalMode.REMINDER) say("ส่งการเตือนแล้ว", "Reminder delivered")
                                    else if (goal.mode == GoalMode.PROJECT_MONITOR) say("ตรวจสถานะแล้ว", "Status observed")
                                    else say("จบการรัน ยังไม่ยืนยันผล", "Run ended — unverified")
                            }
                            Text(phase + " · " + goal.runs + "/" + goal.maxRuns, color = MaterialTheme.colorScheme.primary)
                            Text(DateFormat.getDateTimeInstance().format(Date(goal.dueAt)), style = MaterialTheme.typography.bodySmall)
                            Text(goal.instruction, style = MaterialTheme.typography.bodyMedium, maxLines = 5)
                            if (goal.mode != GoalMode.REMINDER) Text(
                                (host.projects().singleOrNull { it.id == goal.projectId }?.name ?: goal.projectId) + " / " + goal.chatId,
                                style = MaterialTheme.typography.bodySmall)
                            if (goal.detail.isNotBlank() && (goal.phase == GoalPhase.REVIEW || goal.mode == GoalMode.PROJECT_MONITOR)) Text(goal.detail, style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (goal.phase == GoalPhase.WAITING || goal.phase == GoalPhase.QUEUED) TextButton(onClick = {
                                    val safe = goal.phase == GoalPhase.WAITING || host.companionCancel(goal)
                                    if (!safe || !store.replace(goal, goal.copy(phase = GoalPhase.CANCELLED, detail = "cancelled_by_user")))
                                        info = say("งานเปลี่ยนสถานะแล้ว โปรดตรวจสอบอีกครั้ง", "The task changed; refresh its status.")
                                }) { Text(say("ยกเลิก", "Cancel")) }
                                if (goal.phase == GoalPhase.RUNNING && goal.maxRuns > goal.runs + 1) TextButton(onClick = {
                                    store.replace(goal, goal.copy(maxRuns = goal.runs + 1))
                                }) { Text(say("หยุดการทำซ้ำ", "Stop repeating")) }
                                if (goal.mode == GoalMode.REMINDER && goal.due(System.currentTimeMillis())) TextButton(onClick = {
                                    CompanionGoalPolicy.remind(goal, System.currentTimeMillis())?.let { store.replace(goal, it) }
                                }) { Text(say("รับทราบ", "Acknowledge")) }
                                if (goal.terminal || goal.phase == GoalPhase.REVIEW) TextButton(onClick = { store.remove(goal) }) {
                                    Text(say("นำออก", "Remove"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    confirm?.let { goal ->
        AlertDialog(onDismissRequest = { confirm = null }, title = { Text(say("ยืนยันเป้าหมาย", "Confirm goal")) },
            text = { Text(CompanionTools.review(host, goal) ?: say("ปลายทางไม่พร้อม", "Destination unavailable")) },
            confirmButton = { TextButton(onClick = {
                val result = CompanionTools.commit(context, host, goal)
                info = if (result.status == "succeeded") {
                    if ((result.payload as? org.json.JSONObject)?.optBoolean("background_reminder_registered") == true)
                        say("บันทึกเป้าหมายแล้ว (ยังไม่ได้เริ่มงาน)", "Goal saved; execution has not started.")
                    else say("บันทึกแล้ว แต่ตั้งการเตือนเบื้องหลังไม่ได้ เปิด Orqen เพื่อให้โฮสต์ตรวจงาน",
                        "Saved, but background scheduling is unavailable. Open Orqen to check due work.")
                    } else say("บันทึกไม่ได้ ตรวจสอบปลายทางและพื้นที่จัดเก็บ", "Not saved; check destination and storage.")
                if (result.status == "succeeded") { create = false; title = ""; instruction = "" }
                confirm = null
            }) { Text(say("ยืนยัน", "Confirm")) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(say("ยกเลิก", "Cancel")) } })
    }
}

@Composable
private fun CompanionSelect(label: String, items: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { open = true }, enabled = items.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text(label) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onSelect(id) })
            }
        }
    }
}
