package com.orqen.harness.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.ui.res.stringResource
import com.orqen.harness.R
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.orqen.harness.voice.AssistantApproval
import com.orqen.harness.voice.GLOBAL_CALL
import com.orqen.harness.voice.VoiceAgentAccess
import com.orqen.harness.voice.VoiceChatOwner
import java.util.Locale

@Composable
internal fun AssistantAccessButton(owner: VoiceChatOwner, turn: String, compact: Boolean = false, showReview: Boolean = true) {
    val context = LocalContext.current
    val thai = Locale.getDefault().language == "th"
    var menu by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(VoiceAgentAccess.read(context)) }
    var change by remember { mutableStateOf<VoiceAgentAccess?>(null) }

    val showMenu = { mode = VoiceAgentAccess.read(context); menu = true }
    if (compact) CompactComposerIcon(
        if (mode == VoiceAgentAccess.CONVERSATION || mode == VoiceAgentAccess.READ_ONLY) Icons.Default.Lock
            else Icons.Default.Security,
        stringResource(R.string.chat_assistant_access, if (thai) mode.thai else mode.display),
        MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, onClick = showMenu,
    ) else TextButton(onClick = showMenu) { Text(if (thai) "สิทธิ์ AI" else "AI access") }
    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        VoiceAgentAccess.entries.forEach { level ->
            DropdownMenuItem(text = { Text((if (mode == level) "✓ " else "") + if (thai) level.thai else level.display) },
                onClick = { menu = false; change = level })
        }
    }
    change?.let { level ->
        AlertDialog(onDismissRequest = { change = null },
            title = { Text(if (thai) level.thai else level.display) },
            text = { Text(when {
                thai && level == VoiceAgentAccess.FULL ->
                    "ผู้ช่วยหลักทั้งแชทและโทรใช้เครื่องมือ Orqen ที่รองรับ อ่านและแก้ไฟล์ ส่งงาน เปลี่ยนการตั้งค่า และเรียก MCP ที่ตรวจสอบแล้วโดยไม่ถามซ้ำ การลบทั้งโปรเจกต์ต้องยืนยันเอง ไม่ข้ามสิทธิ์ Android หรือคำสั่งภายนอกที่ตรวจขอบเขตไม่ได้"
                level == VoiceAgentAccess.FULL ->
                    "Main chat and calls can use supported tools, read and edit files, delegate work, change settings, and call checked MCP without repeated approvals. Whole-project deletion needs owner confirmation. Android permissions and opaque external commands are not bypassed."
                thai -> "ใช้กับผู้ช่วยหลักทั้งแชทและโทร ไม่เพิ่มสิทธิ์ Android หรือให้ AI เปลี่ยนสิทธิ์ตัวเอง"
                else -> "Applies to main chat and calls. This never grants Android permissions or self-escalation."
            }) },
            confirmButton = { TextButton(onClick = {
                VoiceAgentAccess.save(context, level); mode = level; change = null
            }) { Text(if (thai) "บันทึก" else "Save") } },
            dismissButton = { TextButton(onClick = { change = null }) { Text(if (thai) "ยกเลิก" else "Cancel") } })
    }
    if (showReview && owner != GLOBAL_CALL) AssistantReviewDialog(owner, turn)
}

/** Global calls render this from the root so minimizing the call doesn't hide a review. */
@Composable
internal fun AssistantReviewDialog(owner: VoiceChatOwner, turn: String) {
    val thai = Locale.getDefault().language == "th"
    val waiting by AssistantApproval.state.collectAsState()
    waiting?.takeIf { it.owner == owner && it.turn == turn }?.let { request ->
        AlertDialog(onDismissRequest = { AssistantApproval.decide(request.id, false) },
            title = { Text(if (thai) "ตรวจคำสั่งก่อนอนุญาต" else "Review before allowing") },
            text = { Column { Text(request.title); Text(request.details) } },
            confirmButton = { TextButton(onClick = { AssistantApproval.decide(request.id, true) })
                { Text(if (thai) "อนุญาตครั้งนี้" else "Allow once") } },
            dismissButton = { TextButton(onClick = { AssistantApproval.decide(request.id, false) })
                { Text(if (thai) "ไม่อนุญาต" else "Deny") } })
    }
}
