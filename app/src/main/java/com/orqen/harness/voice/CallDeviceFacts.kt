package com.orqen.harness.voice

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun callDeviceAnswer(raw: String, thai: Boolean, now: ZonedDateTime = ZonedDateTime.now()): String? {
    val text = raw.trim().trimEnd('?', '.', '!', ' ')
    val time = Regex("""^(?:(?:ขอทราบ|ช่วยบอก|บอก)\s*)?(?:ตอนนี้\s*)?(?:เวลา\s*)?(?:กี่โมง|เท่าไหร่|เท่าไร)(?:แล้ว|ครับ|ค่ะ|คะ|หน่อย)*$|^(?:what(?:'s| is) the time(?: now)?|what time is it(?: now)?|current time|tell me the time)$""", RegexOption.IGNORE_CASE)
    val date = Regex("""^(?:วันนี้)?\s*(?:วันอะไร|วันที่(?:เท่าไหร่|เท่าไร))(?:ครับ|ค่ะ|คะ|หน่อย)?$|^(?:what day is it|what(?:'s| is) the date(?: today)?|today's date)$""", RegexOption.IGNORE_CASE)
    return when {
        time.matches(text) && (!thai || Regex("""เวลา|โมง|ตอนนี้|time""", RegexOption.IGNORE_CASE).containsMatchIn(text)) -> if (thai) "ตอนนี้ ${now.hour} นาฬิกา ${now.minute} นาทีค่ะ"
            else "It’s ${now.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))} on this device."
        date.matches(text) -> if (thai) "วันนี้วันที่ ${now.dayOfMonth} เดือน ${now.monthValue} ปี ${now.year + 543} ค่ะ"
            else "Today is ${now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, uuuu", Locale.ENGLISH))} on this device."
        else -> null
    }
}

private val audibleCheck = Regex("""(?:เช็ก|เช็ค|ตรวจ|ค้น|ขอดู|ช่วยดู|รายชื่อ|ลิสต์|ชื่ออะไร|check|look up|inspect|search|list.*projects)""", RegexOption.IGNORE_CASE)
internal fun shouldAcknowledgeCallCheck(words: String): Boolean =
    audibleCheck.containsMatchIn(words) || spokenAttachment(words) != SpokenAttachment.NONE ||
        voiceIntent(words) == VoiceIntent.PROJECT_WORK
