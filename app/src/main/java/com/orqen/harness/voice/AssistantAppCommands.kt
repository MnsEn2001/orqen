package com.orqen.harness.voice

/** Deliberate app operations. Model-generated text is never parsed as an app command. */
internal sealed interface AssistantAppCommand {
    data object ReviewSettings : AssistantAppCommand
    data object OptimizeSettings : AssistantAppCommand
    data object OpenSettings : AssistantAppCommand
    data object ListSkills : AssistantAppCommand
    data object ListMcp : AssistantAppCommand
    data object DeviceInfo : AssistantAppCommand
    data object CallHistory : AssistantAppCommand
    data class SetTheme(val mode: String) : AssistantAppCommand
    data class InspectSkill(val name: String) : AssistantAppCommand
    data class TestMcp(val name: String) : AssistantAppCommand
    data class InstallSkill(val name: String) : AssistantAppCommand
    data class ConfigureMcp(val name: String) : AssistantAppCommand
    val changesOrNavigates: Boolean get() = this !in setOf(ReviewSettings, ListSkills, ListMcp, DeviceInfo, CallHistory) && this !is InspectSkill
}

internal fun assistantAppCommand(raw: String): AssistantAppCommand? {
    val text = raw.trim().replace(Regex("""^(?:ช่วย|โปรด|ขอ|please\s+)\s*""", RegexOption.IGNORE_CASE), "")
    fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
    // Do not turn advice, negations, quotes, or a capabilities question into a side effect.
    if (rx("""[“”"]|^(?:ถ้า|สมมติ|ไม่ต้อง|อย่า|วิธี|สอน|อธิบาย|how\b|can i\b|do not\b|don't\b)|(?:ยังไง|อย่างไร|คืออะไร|ได้ไหม|ได้มั้ย|หรือเปล่า|\?)$""").containsMatchIn(text)) return null
    val requestedTheme = rx("""^(?:ตั้ง|เปลี่ยน|ปรับ)(?:ค่า)?\s*ธีม\s*(?:เป็น|แบบ|สี)?\s*(มืด|เข้ม|สว่าง|อ่อน|ตามระบบ)\s*(?:ให้หน่อย|ครับ|ค่ะ|นะ)?$|^set (?:the )?theme (?:to )?(dark|light|system)$""")
        .find(text)
    if (requestedTheme != null) {
        val label = requestedTheme.groupValues.drop(1).firstOrNull(String::isNotBlank).orEmpty().lowercase()
        val mode = when (label) { "มืด", "เข้ม", "dark" -> "DARK"; "สว่าง", "อ่อน", "light" -> "LIGHT"; else -> "SYSTEM" }
        return AssistantAppCommand.SetTheme(mode)
    }
    if (rx("""(?:สเปกเครื่อง|สเปคเครื่อง|ข้อมูลเครื่อง|หน่วยความจำเครื่อง|พื้นที่ว่างในเครื่อง|device specs|device information|free storage)""")
            .containsMatchIn(text) && !rx("""^(?:ตั้งค่า|ปรับ|ลบ|เคลียร์)""").containsMatchIn(text)) return AssistantAppCommand.DeviceInfo
    if (rx("""^(?:ดู|ตรวจ(?:สอบ)?|เช็ก|เช็ค|สรุป|count|check|show)\s*(?:จำนวน)?\s*(?:ประวัติการโทร|ประวัติสาย|call history)""")
            .containsMatchIn(text)) return AssistantAppCommand.CallHistory
    val testMcp = rx("""^(?:ทดสอบ|test)\s*(?:การเชื่อมต่อ)?\s*MCP\s*:?\s*(.+?)\s*(?:ให้หน่อย|ครับ|ค่ะ|หน่อย)?$""")
        .matchEntire(text)
    if (testMcp != null) return AssistantAppCommand.TestMcp(testMcp.groupValues[1].trim().take(100))
    val inspectSkill = rx("""^(?:ตรวจสอบ|ตรวจ|เช็ก|เช็ค|inspect|check)\s*(?:สกิล|skill)\s*:?\s*(.+?)\s*(?:ให้หน่อย|ครับ|ค่ะ|หน่อย)?$""")
        .matchEntire(text)
    if (inspectSkill != null && inspectSkill.groupValues[1].trim() !in setOf("ทั้งหมด", "ให้หน่อย", "ในแอป"))
        return AssistantAppCommand.InspectSkill(inspectSkill.groupValues[1].trim().take(100))
    if (rx("""^(?:(?:ติดตั้ง|ลง|เพิ่ม)\s*(?:สกิล|สกิลล์|skill)\s*|install\s+(?:the\s+)?skill\s*)""").containsMatchIn(text)) {
        return AssistantAppCommand.InstallSkill(text.replaceFirst(rx("""^(?:(?:ติดตั้ง|ลง|เพิ่ม)\s*(?:สกิลล์|สกิล|skill)\s*|install\s+(?:the\s+)?skill\s*)"""), "")
            .replace(rx("""\s*(?:ให้หน่อย|ครับ|ค่ะ|หน่อย)$"""), "").trim().take(140))
    }
    val mcp = rx("""^(?:ติดตั้ง|เพิ่ม|เชื่อม|ตั้งค่า|เพิ่มเซิร์ฟเวอร์|install|add|configure|connect)\s*(?:(?:mcp)\s*(.*?)|(.*?)\s*mcp)\s*(?:ให้หน่อย|ครับ|ค่ะ|หน่อย)?$""").matchEntire(text)
    if (mcp != null) return AssistantAppCommand.ConfigureMcp(mcp.groupValues.drop(1).firstOrNull(String::isNotBlank).orEmpty().trim().take(90))
    if (rx("""^(?:รายการ|รายชื่อ|ดู|เช็ก|ตรวจ|มี|list|show).*(?:สกิล|skill)""").containsMatchIn(text)) return AssistantAppCommand.ListSkills
    if (rx("""^(?:รายการ|รายชื่อ|ดู|เช็ก|ตรวจ|มี|list|show).*mcp""").containsMatchIn(text)) return AssistantAppCommand.ListMcp
    if (rx("""^(?:ดู|ตรวจ|ตรวจสอบ|สรุป|เช็ก|review|show|check).*(?:การตั้งค่า|ตั้งค่า|settings)""").containsMatchIn(text))
        return AssistantAppCommand.ReviewSettings
    if (rx("""^(?:ตั้งค่า|ปรับ(?:การ)?ตั้งค่า|จัดการตั้งค่า).{0,45}(?:แอป|แอพ|app|ระบบ|เหมาะสม|แนะนำ)|^(?:optimize|configure|set up)\s+(?:the\s+)?(?:orqen|app)(?:\s+settings)?$""").containsMatchIn(text))
        return AssistantAppCommand.OptimizeSettings
    if (rx("""^(?:เปิด|ไปที่|เข้า)\s*(?:หน้า)?\s*(?:การตั้งค่า|ตั้งค่า)(?:\s*แอป)?$|^open (?:app )?settings$""").containsMatchIn(text))
        return AssistantAppCommand.OpenSettings
    return null
}
