package com.orqen.harness.ui

import com.orqen.harness.model.ChatMessage
import com.orqen.harness.runtime.WorkspaceSurvey

internal enum class ProjectTurn {
    DISCUSS, EXECUTE, APPROVE;

    companion object {
        private val approval = Regex("""(?:ทำตามนี้เลย|ทำตามแผน(?:นี้)?เลย|เริ่มตามแผน|(?:ก็)?เอาตาม(?:นั้น|นี้)เลย|go ahead|implement (?:this|the) plan)(?:ครับ|ค่ะ|นะ|[.! ])*""")
        private val explicitApproval = Regex("""^(?:(?:โอเค|ตกลง|ออ|อ๋อ|อืม)[\s,.:!]*)?(?:ก็)?(?:เอาตาม(?:นั้น|นี้)เลย|ทำตาม(?:นั้น|นี้|แผน(?:นี้)?)เลย|เริ่มตามแผน)(?:\s*(?:(?:ช่วย)?(?:ทำ|จัด|สั่ง)มา(?:ให้(?:ผม|ฉัน|เรา))?หน่อย|ครับ|ค่ะ|นะ|[.!]))*\s*$""")
        private val contextualApproval = Regex("""^(?:(?:โอเค|ok|okay|ตกลง|อืม)[\s,.!]*(?:ครับ|ค่ะ|คะ|นะ)?[\s,.!]*)?(?:(?:ถ้างั้น|งั้น)\s*)?(?:ก็\s*)?(?:(?:เอา)?ตาม(?:นั้น|นี้)เลย(?:\s*ตามที่(?:คุณ|เธอ)?แนะนำ(?:เลย)?)?|(?:เอา)?ตามที่(?:คุณ|เธอ)?แนะนำ(?:เลย)?|เริ่มทำ(?:งาน)?(?:ได้)?เลย|ลงมือ(?:ทำ)?(?:ตามแผน(?:นี้|\s*[0-9]+\s*หน้า)?)?(?:ได้เลย|เลย)?)(?:\s*(?:ครับ|ค่ะ|คะ|นะ|[.!]))*\s*$""")
        private val instruction = Regex("""^(?:(?:ช่วย|กรุณา|โปรด|เพิ่มงาน)\s*)?(?:แก้|เพิ่ม|สร้าง|ลบ|เปลี่ยน|เขียน|รัน|ทดสอบ|ปรับ|ย้าย|ติดตั้ง|ทำให้|จัด(?:หน้า|วาง|องค์ประกอบ|ใหม่))|^(?:please\s+)?(?:fix|add|create|delete|change|write|run|test|update|implement|build|rename|remove)\b""")
        private val question = Regex("""[?？]|^(?:ถ้า|สมมติ|ตัวอย่าง|คำว่า|ข้อความ|อธิบาย|ขอแผน|ช่วยวางแผน|why\b|how\b|what\b)|(?:ไหม|มั้ย|หรือเปล่า|อย่างไร|ยังไง|หมายถึงอะไร|คืออะไร)""")
        private val continuation = Regex("""^(?:ใช่ประมาณนั้นเลย|ใช่ประมาณนั้น|ประมาณนั้นเลย|ก็เอาตามนั้นเลย|เอาตามนั้นเลย|เอาตามนี้เลย|ทำตามนี้เลย|โอเค|ตกลง|(?:okay|ok|yes|sure)\b)[\s,.:!]*""")
        private val conversationalLead = Regex("""^(?:(?:อ๋อ|ออ|อ้อ|เอ่อ|อ่า|อืม|คือว่า|คือ|ทีนี้|งั้น)(?=\s|ช่วย|สร้าง|ทำ|เขียน|จัด|ผม|ฉัน|เรา|ขอ)|(?:oh|well)[,\s]+)[\s,.:!]*""")
        private val requestPrefix = Regex("""^(?:(?:ผม|ฉัน|เรา)\s*)?(?:ต้องการ|อยาก)(?:\s*ให้(?:คุณ|เธอ|เรา)?)?\s*|^(?:i (?:want|need) (?:you )?to)\s+""")

        private val resume = Regex("""^(?:(?:ช่วย|โปรด|กรุณา)\s*)?(?:(?:ทำ(?:งาน)?|แก้(?:งาน|โค้ด)?|สานงาน)ต่อ|(?:please\s+)?(?:continue|resume)\b)(?:\s*(?:จากจุดเดิม|งานเดิม|(?:จาก)?ที่(?:ค้าง(?:ไว้|อยู่)?|หยุด(?:ไป|ไว้)?|พัก(?:ไว้)?)|ให้เสร็จ|จนเสร็จ|หน่อย|ด้วย|ครับ|ค่ะ|นะ|the (?:same|previous) (?:task|work)|the work|please|[.!]))*\s*$""")
        private val planAndExecute = Regex("""^(?:(?:คุณ|เธอ)\s*)?(?:ช่วย\s*)?(?:คิด|วางแผน|วิเคราะห์|ตรวจสอบ)(?:ให้(?:หน่อย|ผม|ฉัน))?\s*(?:แล้วก็|แล้วค่อย|แล้ว|จากนั้น|เสร็จแล้ว)\s*(?:ก็)?(?:ช่วย\s*)?(?:ลงมือ|ทำต่อ|สร้าง|เขียน|แก้|ปรับ|เพิ่ม|จัด(?:หน้า|วาง|องค์ประกอบ|ใหม่))""")
        // “ช่วยแก้…ได้ไหม” asks us to act; “เปลี่ยน…ได้ไหม” can be a feasibility question.
        private val politeAction = Regex("""^(?:ช่วย|กรุณา|โปรด)\s*(?:แก้|เพิ่ม|เปลี่ยน|เขียน|ปรับ|ทดสอบ|ทำให้)[^?？]*(?:ได้|ให้หน่อย)(?:ไหม|มั้ย)(?:ครับ|ค่ะ|คะ|นะ|[?？!. ])*$|^(?:can|could|would) you\s+(?:please\s+)?(?:fix|add|change|update|implement|build|test)\b[^?？]*[?？]?$""")
        private val executeEarlierPlan = Regex("""^(?:ช่วย\s*)?(?:ทำ|ลงมือทำ|ลงมือ|เริ่มทำ)ตามแผน(?:เดิม|ก่อนหน้า|ที่คุยกัน)(?:\s*(?:เลย|ให้เสร็จ|ครับ|ค่ะ|นะ|[.!]))*$""")
        private val followUpOnly = Regex("""^(?:โอเค|ออ|อ๋อ|ตกลง|รับทราบ|ขอบคุณ|thanks|thank you|okay|ok)(?:ครับ|ค่ะ|นะ|[!. ])*$""", RegexOption.IGNORE_CASE)
        private val address = Regex("""^(?:คุณ|เธอ)\s*(?=ช่วย|กรุณา|โปรด|สร้าง|แก้|ทำ|คิด|วางแผน|ตรวจสอบ)""")
        private val websiteBuild = Regex("""^(?:ช่วย\s*|กรุณา\s*)?(?:สร้าง|ทำ|เขียน)\s*(?:หน้าเว็บ|เว็บไซต์|เว็บ|landing page)|^(?:please\s+)?(?:build|create|make|write)\s+(?:(?:a|the)\s+)?(?:website|web\s+(?:page|app)|landing page)\b""")
        private val advice = Regex("""^(?:ถ้า|สมมติ|อธิบาย|ขอแผน|ช่วยวางแผน|ช่วยอธิบาย|why\b|how\b|what\b)|(?:ต้องทำยังไง|ทำยังไง|วิธีทำ|ทำได้จริงหรือเปล่า|เป็นไปได้ไหม)""")

        private fun direct(text: String): String {
            var directive = text.trim().lowercase()
            repeat(6) {
                val leading = conversationalLead.find(directive) ?: continuation.find(directive) ?: requestPrefix.find(directive) ?: address.find(directive) ?: return@repeat
                val remainder = directive.drop(leading.value.length).trimStart()
                if (remainder.isNotEmpty()) directive = remainder
            }
            return directive
        }

        /** A compound edit + test is still editing work, not a read-only browser run. */
        fun requestsProjectChanges(text: String): Boolean {
            val directive = direct(text)
            if (advice.containsMatchIn(directive)) return false
            return WorkspaceSurvey.isCompoundTurn(directive) || planAndExecute.containsMatchIn(directive) || Regex(
                """^(?:(?:ช่วย|กรุณา|โปรด)\s*)?(?:แก้|เพิ่ม|สร้าง|เปลี่ยน|เขียน|ปรับ|จัด(?:หน้า|องค์ประกอบ|ใหม่))|^(?:please\s+)?(?:fix|add|create|change|write|update|implement|build)\b"""
            ).containsMatchIn(directive)
        }

        fun isWebsiteCreation(text: String): Boolean {
            val directive = direct(text)
            return websiteBuild.containsMatchIn(directive) && !advice.containsMatchIn(directive)
        }

        fun referencesEarlierPlan(text: String): Boolean =
            Regex("""แผนเดิม|แผน(?:ก่อนหน้า|ที่คุยกัน)|(?:earlier|previous|original|existing) plan""", RegexOption.IGNORE_CASE)
                .containsMatchIn(text)

        fun wantsResume(text: String): Boolean = resume.matches(direct(text))

        fun shouldSteer(text: String): Boolean {
            val original = text.trim().lowercase()
            val directive = direct(original)
            if (directive.isBlank() || followUpOnly.matches(original)) return false
            return when (classify(original)) {
                APPROVE -> false // A repeated approval is not an extra instruction.
                EXECUTE -> !wantsResume(original)
                DISCUSS -> !question.containsMatchIn(directive) && !advice.containsMatchIn(directive) &&
                    !Regex("""^(?:สวัสดี|หวัดดี|ขอบคุณ|hello\b|hi\b|tell me\b|ขอคำแนะนำ)""").containsMatchIn(directive)
            }
        }

        fun classify(text: String): ProjectTurn {
            val value = text.trim().lowercase()
            val directive = direct(value)
            return when {
                isWebsiteCreation(value) || wantsResume(value) || planAndExecute.containsMatchIn(directive) ||
                    WorkspaceSurvey.isReadOnlyTurn(directive) || WorkspaceSurvey.isCompoundTurn(directive) -> EXECUTE
                (politeAction.matches(directive) || executeEarlierPlan.matches(directive)) &&
                    !advice.containsMatchIn(directive) -> EXECUTE
                contextualApproval.matches(value) || contextualApproval.matches(directive) -> APPROVE
                question.containsMatchIn(value) || question.containsMatchIn(directive) -> DISCUSS
                explicitApproval.matches(value) || approval.matches(value) || approval.matches(directive) -> APPROVE
                instruction.containsMatchIn(directive) -> EXECUTE
                else -> DISCUSS
            }
        }

        fun plan(messages: List<ChatMessage>): String? {
            val history = ProjectChatRevisions.active(messages)
            var end = history.size
            repeat(3) {
                val answer = history.getOrNull(end - 1) ?: return null
                val request = history.getOrNull(end - 2) ?: return null
                val readPlan = WorkspaceSurvey.isReadOnlyTurn(request.text) ||
                    WorkspaceSurvey.request(request.text)?.wantsPlan == true ||
                    Regex("""^(?:(?:ช่วย|ขอ)\s*)?(?:วางแผน|แผน|plan\b)""", RegexOption.IGNORE_CASE).containsMatchIn(direct(request.text))
                if (answer.fromUser || !request.fromUser || answer.text.isBlank() ||
                    answer.workReport?.fileCount?.let { it > 0 } == true ||
                    !readPlan && (answer.workReport != null || answer.workItems.isNotEmpty())) return null
                val proposal = ProjectChatProse.filter(answer.text)
                val oldWebsiteDiscussion = isWebsiteCreation(request.text) &&
                    Regex("""ไม่มีสิทธิ์เข้าถึงไฟล์|ไม่มีเครื่องมือ|no (?:tools|file access)|ข้อเสนอ:""", RegexOption.IGNORE_CASE)
                        .containsMatchIn(proposal)
                val turn = classify(request.text)
                if ((turn == DISCUSS || turn == APPROVE || oldWebsiteDiscussion || readPlan) &&
                    Regex("""แผน|ขั้นตอน|ข้อเสนอ|ลำดับที่จะลงมือ|แนะนำให้เพิ่ม|plan\b|steps\b|^\s*1[.)]""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
                        .containsMatchIn(proposal)) return proposal
                // A previous confirmation routed to read-only chat could leave behind only
                // pasted code. Look past that reply, never past a real work report.
                if (turn != APPROVE || proposal == answer.text.trim() || answer.text.length < 120) return null
                end -= 2
            }
            return null
        }
    }
}
