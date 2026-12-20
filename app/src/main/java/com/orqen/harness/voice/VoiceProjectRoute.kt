package com.orqen.harness.voice

import com.orqen.harness.model.ChatAttachment
import com.orqen.harness.model.ChatMessage
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.isAntigravityRoute
import com.orqen.harness.ui.canSpeakReply
import kotlinx.coroutines.flow.Flow
import java.io.File

/** Main-thread-only bridge to the existing chat host. It is not a second agent/tool loop. */
internal data class VoiceChatOwner(val projectId: String, val chatId: String) {
    val key: String get() = "$projectId/$chatId"
}

internal data class VoiceChatTarget(
    val owner: VoiceChatOwner,
    val profile: ProviderProfile,
    val agent: AgentKind,
    val projectName: String,
    val chatTitle: String,
    val attachment: ChatAttachment? = null,
    val image: File? = null,
    val context: List<VoiceLine> = emptyList(),
)

internal interface VoiceProjectRoute : GlobalAssistantHost, com.orqen.harness.companion.CompanionGoalHost {
    fun projectPermissionMode(owner: VoiceChatOwner): com.orqen.harness.runtime.PermissionMode? = null
    fun workspaceBinding(owner: VoiceChatOwner): AssistantWorkspaceBinding? = null
    // For Global evidence reads: bind an existing registered workspace and optional exact chat.
    fun projectEvidenceBinding(projectId: String, chatId: String?): AssistantWorkspaceBinding? = null
    fun submitBoundSpokenWork(call: VoiceCallStart, target: VoiceChatTarget, utterance: String): VoiceAdmission = VoiceAdmission.Rejected
    fun canSubmitBoundSpokenWork(target: VoiceChatTarget, utterance: String): Boolean = false
    fun dispatchScopedProject(scope: AssistantExecutionScope, instruction: String, imageNotes: String? = null): VoiceAdmission = VoiceAdmission.Rejected
    fun scopedProjectStatus(owner: VoiceChatOwner): org.json.JSONObject? = null
    fun projectDetails(projectId: String): org.json.JSONObject? = null
    fun dispatchGlobalProject(projectId: String, chatId: String, instruction: String, operationId: String): Pair<VoiceChatOwner, VoiceAdmission>? = null
    fun dispatchProject(projectId: String, chatId: String?, instruction: String): Pair<VoiceChatOwner, VoiceAdmission>? = null
    suspend fun directProjectMutation(scope: AssistantExecutionScope, tool: String, args: org.json.JSONObject,
        binding: AssistantWorkspaceBinding, canContinue: () -> Boolean): AssistantResult =
        AssistantResult("rejected", "Direct editing is unavailable.")
    suspend fun projectExcerpt(projectId: String, path: String, from: Int, count: Int): org.json.JSONObject? = null
    suspend fun projectToolDiagnostics(projectId: String, chatId: String, limit: Int,
        filter: AssistantRunEvidence.Filter = AssistantRunEvidence.Filter()): org.json.JSONObject? = null
    suspend fun inspectWorkspace(projectId: String, mode: String, path: String, query: String,
        offset: Int, limit: Int): org.json.JSONObject? = null
    suspend fun projectHistory(projectId: String, chatId: String, limit: Int): org.json.JSONObject? = null
    fun resumableTask(projectId: String, chatId: String): String? = null
    fun resumeGlobalProject(projectId: String, chatId: String, taskId: String, operationId: String): VoiceAdmission? = null
    fun resumeProject(projectId: String, chatId: String, taskId: String): Boolean = false
    fun setting(key: String): String? = null
    fun settingRevision(key: String): Long? = null
    fun saveSetting(key: String, value: String): Boolean = false
    fun target(owner: VoiceChatOwner, utterance: String): VoiceChatTarget?
    fun submit(target: VoiceChatTarget, utterance: String, imageNotes: String?): VoiceAdmission
    fun stopObservedRun(projectId: String, chatId: String, runId: String): Boolean = false
    fun cancelQueuedProject(projectId: String, chatId: String, taskId: String): Boolean = false
    fun stopProjectWork(projectId: String, chatId: String?): Boolean
    fun report(owner: VoiceChatOwner, text: String): Boolean
    fun watch(owner: VoiceChatOwner, userId: String): Flow<VoiceWorkStatus>
}

internal sealed interface VoiceAdmission {
    data class Posted(val userId: String, val running: Boolean, val followUp: Boolean = false) : VoiceAdmission
    data class Queued(val taskId: String) : VoiceAdmission
    data object Approval : VoiceAdmission
    data object NoExactResume : VoiceAdmission
    data object Rejected : VoiceAdmission
}

/** There is no independent approval level for a bound project call. */
internal fun projectCallAccess(mode: com.orqen.harness.runtime.PermissionMode?): VoiceAgentAccess = when (mode) {
    com.orqen.harness.runtime.PermissionMode.FULL_ACCESS, com.orqen.harness.runtime.PermissionMode.FULL_AUTO -> VoiceAgentAccess.FULL
    com.orqen.harness.runtime.PermissionMode.CONFIRM_ALL, com.orqen.harness.runtime.PermissionMode.CONFIRM_RISKY -> VoiceAgentAccess.ASK
    null -> VoiceAgentAccess.CONVERSATION
}

internal fun assistantAccess(context: android.content.Context, owner: VoiceChatOwner, host: VoiceProjectRoute): VoiceAgentAccess =
    if (owner == GLOBAL_CALL || owner == GLOBAL_TEXT) VoiceAgentAccess.read(context)
    else projectCallAccess(host.projectPermissionMode(owner))

internal data class VoiceWorkStatus(
    val busy: Boolean,
    val approval: Boolean = false,
    val update: String = "",
    val answer: String = "",
    val failed: Boolean = false,
    val detached: Boolean = false,
)

/** Never infer permission to send a photo from an unrelated conversational remark. */
internal enum class SpokenAttachment { NONE, IMAGE, FILE }

internal fun spokenAttachment(words: String): SpokenAttachment {
    val text = words.lowercase()
    return when {
        listOf("รูปนี้", "ภาพนี้", "รูปที่ส่ง", "ภาพที่ส่ง", "รูปที่แนบ", "ภาพที่แนบ", "รูปที่เพิ่งส่ง", "ภาพล่าสุด",
            "รูปแนบ", "ภาพแนบ", "รูปที่ผมส่ง", "ภาพที่ผมส่ง", "รูปที่เราส่ง", "รูปที่ฉันส่ง", "รูปในแชท", "ภาพในแชท", "this image", "this photo", "this screenshot", "attached image", "attached photo",
            "attached screenshot", "the screenshot i sent", "the image i sent").any(text::contains) -> SpokenAttachment.IMAGE
        listOf("ไฟล์นี้", "ไฟล์ที่แนบ", "ไฟล์แนบ", "ไฟล์ที่ส่ง", "ไฟล์ที่ผมส่ง", "ไฟล์ในแชท", "this attachment", "attached file", "file i sent")
            .any(text::contains) -> SpokenAttachment.FILE
        else -> SpokenAttachment.NONE
    }
}

internal fun lastSpokenAttachment(messages: List<ChatMessage>, kind: SpokenAttachment): ChatAttachment? {
    if (kind == SpokenAttachment.NONE) return null
    return messages.asReversed().asSequence().filter { it.fromUser && !it.superseded }
        .flatMap { it.attachments.asReversed().asSequence() }
        .firstOrNull { kind != SpokenAttachment.IMAGE || it.mimeType.startsWith("image/") }
}

internal fun voiceBoundReplies(messages: List<ChatMessage>, userId: String): List<ChatMessage>? {
    val active = messages.filterNot { it.superseded }
    val start = active.indexOfLast { it.fromUser }
    // No reading from another chat/turn, even if the new turn uses identical words.
    if (start < 0 || active[start].id != userId) return null
    return active.drop(start + 1).filter { it.canSpeakReply() }
}

internal enum class VoiceIntent { CONVERSATION, PROJECT_WORK, POST_SUMMARY }

/** Only an explicit work request crosses the boundary. In particular, a casual "okay" never approves a plan. */
internal fun voiceIntent(words: String): VoiceIntent {
    val text = words.trim().lowercase()
    val post = Regex("""^(?:(?:ช่วย|ขอให้)\s*)?(?:ส่ง|ลง|โพสต์|เขียน)(?:สรุป|ข้อความ|คำตอบ)?\s*(?:นี้|ให้หน่อย)?\s*(?:ลง|เข้า|ไปที่|ใน)?\s*แชท(?:หลัก|งาน|ทำงาน|โปรเจกต์)|^(?:please\s+)?(?:post|send)\s+(?:the |this )?(?:summary|answer|message)\s+(?:in|to)\s+(?:the )?(?:main|project|work) chat""")
    if (post.containsMatchIn(text) || Regex("""^(?:ช่วย\s*)?สรุป.{0,80}(?:ลง|เข้า|ใน)แชท(?:หลัก|ทำงาน|โปรเจกต์)""")
            .containsMatchIn(text)) return VoiceIntent.POST_SUMMARY
    if (Regex("""[“”"]|ไม่ต้อง(?:แก้|ทำ|เริ่ม|ลบ|รัน)|อย่า(?:แก้|ทำ|เริ่ม|ลบ|รัน)|\b(?:don't|do not|rather than)\b""").containsMatchIn(text))
        return VoiceIntent.CONVERSATION
    val checkInProject = Regex("""^(?:ช่วย\s*)?(?:ตรวจสอบ|ตรวจ|เปิดดู|อ่าน)(?:ไฟล์|โค้ด|ภาพ|รูป|สคริปต์|งาน|โปรเจกต์).{0,140}(?:ในโปรเจกต์|ในโปรเจค)|^(?:please\s+)?(?:inspect|check|read) (?:the |this )?(?:file|code|script|attachment).{0,120}in the project""")
         .containsMatchIn(text)
    return if ((checkInProject || com.orqen.harness.ui.ProjectTurn.classify(text) == com.orqen.harness.ui.ProjectTurn.EXECUTE) &&
        !com.orqen.harness.ui.ProjectTurn.wantsResume(text) &&
        (spokenAttachment(text) != SpokenAttachment.IMAGE ||
            com.orqen.harness.ui.ProjectTurn.requestsProjectChanges(text) ||
            Regex("""(?:ลงมือ|ในโปรเจกต์|in the project|apply the)""").containsMatchIn(text))) VoiceIntent.PROJECT_WORK else VoiceIntent.CONVERSATION
}


/** Only the current explicit user utterance can take the normal composer route.
 * Model-produced instructions, conversation references and attachments use the
 * existing scoped path; no private history is copied into the work prompt.
 */
internal fun boundSpokenWorkText(
    raw: String,
    access: VoiceAgentAccess,
    hasPublishedAttachment: Boolean = false,
    explicitBrowserRequest: Boolean = false,
): String? {
    val text = raw.trim()
    if (!access.mayUseProjectComposer() || text.length !in 1..8_000 ||
        text.startsWith('/') || assistantHasSecretText(text) ||
        hasLeakedToolMarkup(text) || (spokenAttachment(text) != SpokenAttachment.NONE && !hasPublishedAttachment) ||
        soundsLikeContinuation(text)) return null
    val classified = voiceIntent(text)
    if (classified != VoiceIntent.PROJECT_WORK && (!explicitBrowserRequest ||
            classified != VoiceIntent.CONVERSATION || !explicitSpokenBrowserRequest(text))) return null
    val privateReference = Regex("""ที่(?:เรา|ผม|ฉัน)คุย|(?:เมื่อกี้|ตะกี้|ก่อนหน้านี้)|ตามที่(?:คุย|บอก)|บทสนทนา(?:นี้|ในสาย)|บันทึก(?:การ)?โทร|(?:this|our|the) (?:call|conversation|transcript)|as (?:we discussed|i said)|what (?:i|we) just said""",
        RegexOption.IGNORE_CASE)
    return text.takeUnless(privateReference::containsMatchIn)
}

private fun VoiceAgentAccess.mayUseProjectComposer() =
    this in setOf(VoiceAgentAccess.ASK, VoiceAgentAccess.TRUSTED, VoiceAgentAccess.FULL)

// The normal chat decides what a browser request can do, including active-tab consent.
// A passing browser keyword in a question or negated sentence is not a work request.
private val spokenBrowserDirective = Regex(
    """^(?:(?:ช่วย|กรุณา|โปรด|ลอง|ขอให้)\s*)?(?:ทดสอบ|ตรวจสอบ|ตรวจ|เช็ก|เช็ค|อ่าน|เปิดดู|ดู|วัด|สรุป|ลองกด|กดปุ่ม|คลิก)|^(?:please\s+)?(?:test|inspect|check|read|measure|review|summarize|click)\b""",
    RegexOption.IGNORE_CASE,
)
private fun explicitSpokenBrowserRequest(text: String): Boolean =
    spokenBrowserDirective.containsMatchIn(text) &&
        !Regex("""[“”"?？]|อย่า|ไม่ต้อง|ยังไง|อย่างไร|(?:ไหม|มั้ย)(?:ครับ|ค่ะ|นะ)?$|\b(?:don['’]t|do not|how|why)\b""",
            RegexOption.IGNORE_CASE).containsMatchIn(text)

private val explicitContinuation = Regex(
    """^(?:(?:โอเค|ตกลง|งั้น|ถ้าอย่างนั้น|okay|ok)[\s,]+)*(?:(?:ก็|งั้น|ถ้างั้น)\s*)?(?:(?:ช่วย|โปรด|กรุณา)\s*)?(?:(?:ทำ(?:งาน)?|แก้(?:งาน|โค้ด)?|สานงาน)ต่อ(?=$|[\s:：,.!?]|จาก|เรื่อง|งาน|ให้|ได้|เลย|หน่อย|ด้วย|ครับ|ค่ะ)|(?:please\s+)?(?:resume|continue)\b(?=\s+(?:the\s+)?(?:same|previous|unfinished|interrupted|work|task|from|where|with|fixing|working)\b|[\s:：,.!]*$))""",
    RegexOption.IGNORE_CASE,
)

/** Recognize continuation-shaped text for routing, never as permission by itself. */
internal fun soundsLikeContinuation(raw: String): Boolean = raw.trim().let {
    com.orqen.harness.ui.ProjectTurn.wantsResume(it) || explicitContinuation.containsMatchIn(it)
}

/** A local continuation uses only a current spoken request, never a model's paraphrase. */
internal fun spokenContinuationText(raw: String, access: VoiceAgentAccess): String? {
    val text = raw.trim()
    if (!access.mayUseProjectComposer() || text.length !in 1..8_000 ||
        hasLeakedToolMarkup(text) || assistantHasSecretText(text) || spokenAttachment(text) != SpokenAttachment.NONE ||
        text.first() in "“”‘’\"" ||
        Regex("""(?:แชทอื่น|โปรเจกต์อื่น|โปรเจคอื่น|อีกแชท|อีกโปรเจ[กค]ต์?|another (?:chat|project)|different (?:chat|project)|new (?:chat|project)|(?:ส่ง|คัดลอก).{0,25}(?:บทสนทนา|ประวัติสาย)|(?:forward|copy).{0,40}(?:call history|transcript))""",
            RegexOption.IGNORE_CASE).containsMatchIn(text)) return null
    if (Regex("""(?:ทำต่อ|ต่อไป)(?:ยังไง|อย่างไร)|(?i)\b(?:how|why)\b""").containsMatchIn(text)) return null
    return text.takeIf(::soundsLikeContinuation)
}

internal fun canResumeBoundVoiceCheckpoint(
    checkpoint: com.orqen.harness.data.TaskCheckpoint,
    owner: VoiceChatOwner,
    managedRoute: String?,
    providerRevision: String,
    runtimeId: String,
    model: String,
): Boolean = matchesBoundVoiceCheckpoint(checkpoint, owner, managedRoute, providerRevision, runtimeId, model) &&
    com.orqen.harness.data.InterruptedTaskSteering.owns(checkpoint, owner.projectId, owner.chatId)

internal fun matchesBoundVoiceCheckpoint(
    checkpoint: com.orqen.harness.data.TaskCheckpoint,
    owner: VoiceChatOwner,
    managedRoute: String?,
    providerRevision: String,
    runtimeId: String,
    model: String,
): Boolean = checkpoint.projectId == owner.projectId && checkpoint.chatId == owner.chatId &&
    managedRoute != null && checkpoint.managedRouteIdentity == managedRoute &&
    (checkpoint.projectProviderRevision == null || checkpoint.projectProviderRevision == providerRevision) &&
    checkpoint.providerId == runtimeId && checkpoint.model == model

/** A completed code run may need a separate check, never a replay or cloud retry. */
internal fun mayCheckFinishedVoiceWork(checkpoint: com.orqen.harness.data.TaskCheckpoint): Boolean =
    checkpoint.phase == com.orqen.harness.data.TaskPhase.DONE && checkpoint.resumeOnRequest &&
        !checkpoint.apkReady && checkpoint.workflowRunId == null && checkpoint.originalPrompt.isNotBlank() &&
        com.orqen.harness.runtime.WorkspaceSurvey.READ_ONLY_MARKER !in checkpoint.originalPrompt &&
        !hasLeakedToolMarkup(checkpoint.originalPrompt) && !assistantHasSecretText(checkpoint.originalPrompt)

/** A config pin, not a credential fingerprint. Account secrets are never read or hashed here. */
internal fun voiceManagedRouteIdentity(profile: ProviderProfile, agent: AgentKind): String? {
    if (agent == AgentKind.ANTIGRAVITY && profile.isAntigravityRoute && profile.model.isNotBlank())
        return com.orqen.harness.intelligence.ContextIntelligence.hash("antigravity-account:" + profile.model)
    if (agent != AgentKind.DEEPSEEK_HARNESS || profile.isAntigravityRoute) return null
    val route = com.orqen.harness.runtime.ManagedDshRoute.from(profile) ?: return null
    val uri = runCatching { java.net.URI(route.baseUrl) }.getOrNull() ?: return null
    if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
    val scope = profile.customProfileId?.let { "CUSTOM:$it" } ?: profile.kind.name
    val data = listOf(scope, route.baseUrl.trimEnd('/'), route.protocol.name, route.model).joinToString("\u0000")
    return java.security.MessageDigest.getInstance("SHA-256").digest(data.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 255) }
}
