package com.orqen.harness.voice

import com.orqen.harness.ui.ProjectTurn

internal val GLOBAL_CALL = VoiceChatOwner("orqen-assistant", "main-call")
internal val GLOBAL_TEXT = VoiceChatOwner("orqen-assistant", "main-text")

internal data class AssistantProject(
    val id: String, val name: String, val description: String, val kind: String,
    val repository: String? = null, val slug: String? = null,
)

internal interface GlobalAssistantHost {
    fun projects(): List<AssistantProject>
    fun summary(projectId: String): String?
    fun activate(projectId: String): VoiceChatOwner?
    suspend fun appAction(command: AssistantAppCommand, thai: Boolean): String = ""
}

internal sealed interface GlobalDecision {
    data class Text(val message: String) : GlobalDecision
    data class Work(val projectId: String, val instruction: String) : GlobalDecision
    data class App(val command: AssistantAppCommand) : GlobalDecision
    data object Chat : GlobalDecision
}

private val projectRef = Regex("""^(?:(?:เข้าไปที่|เข้าไปดู|เข้า|เปิด|เลือก|ไปที่|สรุป|อธิบาย|open|select|switch to|summarize|tell me about)\s*)(?:โปรเจ(?:กต์|ค(?:ต์)?|ก)|โครงการ|project)\s*(.*?)\s*(?:ให้ฟัง|ให้หน่อย|ครับ|ค่ะ)?$""", RegexOption.IGNORE_CASE)
private val directProjectTask = Regex(
    """^(?:ส่ง(?:ข้อความ|คำสั่ง|งาน)?(?:เข้าไป|เข้า|ไป)?(?:ให้|ที่)?|สั่ง(?:งาน)?(?:ให้)?|send (?:to|a task to)\s*)\s*(?:โปรเจ(?:กต์|ค(?:ต์)?|ก)|โครงการ|project)\s*(.+?)\s*(?::|：|ให้ช่วย|ให้ทำ|\sให้\s*|แล้วช่วย)\s*(.+)$""",
    RegexOption.IGNORE_CASE,
)
private val projectWord = Regex("""(?:โปรเจ(?:กต์|ก|ค(?:ต์)?)|โครงการ|(?:^|\W)projects?\b)""", RegexOption.IGNORE_CASE)
private val countProjects = Regex("""(?:กี่|จำนวน(?:ทั้งหมด)?|ทั้งหมดเท่าไหร่|how many|project count|count (?:my )?projects)""", RegexOption.IGNORE_CASE)
private val listProjects = Regex("""(?:ลิสต์|ลิส|รายการ|รายชื่อ|มีอะไรบ้าง|ชื่ออะไร|ชื่อ\s*(?:โครงการ|โปรเจ(?:กต์|ค)|projects?)|แต่ละ(?:โปรเจ|โครงการ)|มี.*(?:โปรเจ|โครงการ).*บ้าง|project names|what are.*projects|list (?:my )?projects|what projects|^(?:ดู|ตรวจ|เช็ก|เช็ค|show|check)\s*(?:โปรเจ|โครงการ|(?:my |the )?projects?))""", RegexOption.IGNORE_CASE)
private val projectAppClarification = Regex("""^(?:ก็)?(?:หมายถึง|พูดถึง|ใน|ก็ใน|แอป|แอพ|orqen|this app|i mean).*(?:แอป|แอพ|นี้|ออแคน|ออร์เคน|orqen|app)""", RegexOption.IGNORE_CASE)
private val ordinal = Regex("""^(?:ที่|หมายเลข|number|no\.?|#)?\s*([0-9๐-๙]+|หนึ่ง|สอง|สาม|สี่|ห้า|หก|เจ็ด|แปด|เก้า|สิบ|one|two|three|four|five|six|seven|eight|nine|ten)$""", RegexOption.IGNORE_CASE)
private fun projectNumber(text: String): Int? {
    val value = ordinal.matchEntire(text.trim())?.groupValues?.get(1)?.lowercase() ?: return null
    return value.map { if (it in '๐'..'๙') '0' + (it - '๐') else it }.joinToString("").toIntOrNull()
        ?: listOf("หนึ่ง","สอง","สาม","สี่","ห้า","หก","เจ็ด","แปด","เก้า","สิบ").indexOf(value).takeIf { it >= 0 }?.plus(1)
        ?: listOf("one","two","three","four","five","six","seven","eight","nine","ten").indexOf(value).takeIf { it >= 0 }?.plus(1)
}

/** A number is a reference into the last spoken/displayed list, never the current recency sort. */
internal class GlobalAssistantSession {
    private var shown = emptyList<String>()
    private var lastRead: Boolean? = null
    private var listPage = 0
    var selected: String? = null
        private set

    fun resolve(raw: String, host: GlobalAssistantHost, thai: Boolean, allowWork: Boolean): GlobalDecision {
        val text = raw.trim().replace(Regex("""^(?:ช่วย|please\s+|ขอ|เอางั้น|งั้น)\s*""", RegexOption.IGNORE_CASE), "")
        val projects = host.projects()
        fun say(th: String, en: String) = GlobalDecision.Text(if (thai) th else en)
        directProjectTask.matchEntire(text)?.let { command ->
            val reference = command.groupValues[1].trim()
            val instruction = command.groupValues[2].trim()
            val number = projectNumber(reference)
            val matches = projects.filter { candidate ->
                when {
                    number != null -> candidate.id == shown.getOrNull(number - 1)
                    reference == "นี้" || reference.equals("current", true) -> candidate.id == selected
                    else -> candidate.name.equals(reference, ignoreCase = true)
                }
            }
            if (matches.size != 1 || instruction.isBlank()) return say(
                "ยังส่งงานไม่ได้ค่ะ ระบุชื่อโปรเจกต์ตรง ๆ หรือเลือกเลขจากรายการก่อน",
                "I need one exact project name or a number from the project list before sending.")
            if (!allowWork) return say("เรียกออแคนก่อนสั่งส่งงานค่ะ", "Say Orqen before assigning the task.")
            return GlobalDecision.Work(matches.single().id, instruction)
        }
        assistantAppCommand(raw)?.let { command ->
            if (command.changesOrNavigates && !allowWork) return say(
                "เรียกออแคนก่อนสั่งให้จัดการแอปค่ะ", "Say Orqen before asking me to change the app.")
            return GlobalDecision.App(command)
        }
        inventory(raw, projects, thai)?.let { return GlobalDecision.Text(it) }
        val reference = projectRef.matchEntire(text)
        if (reference != null) {
            val query = reference.groupValues[1].trim()
            val number = projectNumber(query)
            val matches = if (number != null) projects.filter { it.id == shown.getOrNull(number - 1) }
                else if (query.isEmpty() || query == "นี้" || query.equals("current", true))
                    projects.filter { it.id == selected }
                else projects.filter { it.name.equals(query, ignoreCase = true) }
            if (matches.size != 1) return say(
                "ยังระบุโปรเจกต์ไม่ได้ค่ะ บอกชื่อที่ตรงกัน หรือขอรายการโปรเจกต์แล้วใช้หมายเลขในรายการ",
                "I couldn't identify one project. Use an exact name, or ask for the project list and use its number.")
            val project = matches.single()
            val isSummary = text.startsWith("สรุป") || text.startsWith("อธิบาย") ||
                text.startsWith("summarize", true) || text.startsWith("tell me", true)
            if (!isSummary && !allowWork) return say("เรียกออร์เคนก่อนบอกว่าจะเลือกโปรเจกต์ไหนค่ะ",
                "Say Orqen before selecting the project.")
            if (allowWork) selected = project.id
            val details = if (isSummary) host.summary(project.id) else null
            return GlobalDecision.Text(details ?: if (thai) "เลือกโปรเจกต์ ${project.name} แล้วค่ะ" else "Selected ${project.name}.")
        }
        if (voiceIntent(text) == VoiceIntent.PROJECT_WORK || ProjectTurn.wantsResume(text)) {
            if (!allowWork) return say("ถ้าจะให้ลงมือ ให้เริ่มด้วย ออร์เคน แล้วบอกงานที่ต้องการค่ะ",
                "To start work, say Orqen first, then the task.")
            val project = projects.singleOrNull { it.id == selected } ?: return say(
                "ยังไม่ได้เลือกโปรเจกต์ค่ะ บอกชื่อโปรเจกต์หรือขอรายการก่อน", "Select a project by name, or ask for the project list first.")
            val explicitOrdinal = Regex("""(?:โปรเจ(?:กต์|ค(?:ต์)?)|project)\s*(?:ที่|number|#)\s*([0-9๐-๙]+|หนึ่ง|สอง|สาม|สี่|ห้า|หก|เจ็ด|แปด|เก้า|สิบ|one|two|three|four|five|six|seven|eight|nine|ten)""",
                RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.let(::projectNumber)
            val namesOtherProject = projects.any { other -> other.id != project.id &&
                other.name.isNotBlank() && text.contains(other.name, ignoreCase = true) }
            if (namesOtherProject || explicitOrdinal != null && shown.getOrNull(explicitOrdinal - 1) != project.id)
                return say("ชื่อในคำสั่งไม่ตรงกับโปรเจกต์ที่เลือกค่ะ เลือกโปรเจกต์ปลายทางก่อนสั่งงาน",
                    "That request names a different project. Select it before assigning work.")
            return GlobalDecision.Work(project.id, text)
        }
        if (Regex("""(?:ทั้งเครื่อง|ข้อมูลในโทรศัพท์|ค้นหาไฟล์ในโทรศัพท์|all (?:my )?(?:phone )?files|entire phone|other apps)""",
                RegexOption.IGNORE_CASE).containsMatchIn(text))
            return say("เข้าถึงได้เฉพาะโปรเจกต์ใน Orqen และไฟล์ที่คุณเลือกให้ค่ะ ไม่อ่านข้อมูลส่วนตัวของแอปอื่น",
                "I can use Orqen projects and files you choose, not private data from other apps.")
        return GlobalDecision.Chat
    }

    /** Resolve these from the local registry. A provider is never asked to guess the count. */
    fun inventory(raw: String, projects: List<AssistantProject>, thai: Boolean): String? {
        val words = raw.trim().replace(Regex("""^(?:(?:ช่วย|ขอ|please|ผมอยากรู้)\s*)+""", RegexOption.IGNORE_CASE), "")
        val hasProject = projectWord.containsMatchIn(words)
        val mutation = Regex("""^(?:แก้|เพิ่ม|สร้าง|ลบ|ย้าย|เปลี่ยน|เปิด|เลือก|สรุป|อธิบาย|update|edit|delete|open|select|summarize|create)""",
            RegexOption.IGNORE_CASE).containsMatchIn(words)
        val next = Regex("""^(?:รายการถัดไป|หน้าถัดไป|โปรเจกต์ชุดถัดไป|next page|next projects)(?:ครับ|ค่ะ|หน่อย)?$""",
            RegexOption.IGNORE_CASE).matches(words)
        val count = when {
            hasProject && countProjects.containsMatchIn(words) -> true
            !mutation && hasProject && listProjects.containsMatchIn(words) -> false
            !mutation && hasProject && Regex("""(?:ใน\s*(?:แอป|แอพ|app|orqen)|in (?:this |the )?app|ของเรา|ที่(?:ผม|ฉัน|เรา)สร้าง)""",
                RegexOption.IGNORE_CASE).containsMatchIn(words) -> false
            !mutation && lastRead != null && Regex(
                """^(?:แล้ว\s*)?(?:(?:แต่ละอัน|แต่ละตัว|แต่ละโปรเจ(?:กต์|ค)|พวกนั้น)\s*)?(?:ชื่ออะไร(?:บ้าง)?|มีชื่ออะไรบ้าง)(?:ครับ|ค่ะ|คะ|เหรอ|หรอ|หน่อย)*$""",
                RegexOption.IGNORE_CASE).matches(words) -> false
            !mutation && lastRead != null && projectAppClarification.containsMatchIn(words) -> lastRead
            next && shown.isNotEmpty() -> false
            else -> null
        } ?: return null
        lastRead = count
        val total = if (thai) "ใน Orqen มี ${projects.size} โปรเจกต์ค่ะ" else "There are ${projects.size} projects in Orqen."
        if (count || projects.isEmpty()) return total
        if (next) listPage++ else {
            shown = projects.map { it.id }
            listPage = 0
        }
        val start = listPage * 8
        if (start >= shown.size) {
            listPage = (shown.lastIndex / 8).coerceAtLeast(0)
            return if (thai) "ถึงท้ายรายการโปรเจกต์แล้วค่ะ" else "That was the end of the project list."
        }
        val names = projects.associateBy { it.id }
        val listed = shown.drop(start).take(8).mapIndexedNotNull { offset, id ->
            names[id]?.let { "${start + offset + 1}. ${it.name}" }
        }.joinToString("\n")
        val further = if (start + 8 < shown.size) if (thai) "\nพูดว่า รายการถัดไป เพื่อฟังเพิ่มค่ะ" else "\nSay next page for more." else ""
        return "$total\n$listed$further"
    }

    fun reselect(id: String?) { selected = id }
}

internal data class GrantedAssistantText(val name: String, val lines: List<String>)

/** Only an explicit system picker can replace this in-memory text view. No filesystem enumeration. */
internal object GlobalDocumentAccess {
    var selected: GrantedAssistantText? = null
    private val query = Regex("""^(?:ค้นในไฟล์|search (?:the |this )?file)\s+(.{1,160})$""", RegexOption.IGNORE_CASE)

    fun localReply(input: String, thai: Boolean): String? {
        val term = query.matchEntire(input.trim())?.groupValues?.get(1) ?: return null
        val document = selected ?: return if (thai) "เลือกไฟล์ข้อความหรือ JSON ในแชทผู้ช่วยก่อนค่ะ"
            else "Choose a text or JSON file in the assistant chat first."
        val hits = document.lines.asSequence().mapIndexedNotNull { index, line ->
            line.takeIf { it.contains(term, ignoreCase = true) }?.let {
                "${index + 1}: " + com.orqen.harness.runtime.redactSecrets(it.take(240))
            }
        }.take(12).toList()
        return if (hits.isNotEmpty()) document.name + "\n" + hits.joinToString("\n")
            else if (thai) "ไม่พบคำนี้ในส่วนที่อ่านของไฟล์ที่เลือกค่ะ" else "No matches in the part of the selected file that was read."
    }
}

/** Shared by Global Chat and Global Call. Recognition/playback and transcripts stay separate. */
internal fun globalAssistantLocalReply(
    context: android.content.Context,
    owner: VoiceChatOwner,
    host: VoiceProjectRoute,
    utterance: String,
    thai: Boolean,
): String? {
    if (owner !in setOf(GLOBAL_TEXT, GLOBAL_CALL)) return null
    val time = callDeviceAnswer(utterance, thai)
    if (time != null || assistantAccess(context, owner, host) == VoiceAgentAccess.CONVERSATION) return time
    return AssistantUtilityTools.explicitCalculation(utterance, thai)
        ?: localAssistantProjectSearch(utterance, host::projects, thai)
        ?: GlobalDocumentAccess.localReply(utterance, thai)
}
