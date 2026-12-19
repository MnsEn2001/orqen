package com.orqen.harness.ui

/** Narrow, first-turn refinement without spending provider tokens before the user confirms. */
internal object ProjectIdeaPicker {
    data class Choice(val label: String, val draft: String)
    data class Offer(val prompt: String, val choices: List<Choice>, val language: String) {
        fun messageId(userMessageId: String) = PREFIX + userMessageId + ":" + language
    }
    private const val PREFIX = "orqen-idea-"
    private val thai = Regex(
        """(?:(?:ผม|ฉัน|เรา)\s*)?(?:(?:ต้องการ|อยาก)(?:\s*ให้(?:คุณ|เธอ|เรา)?)?\s*)?(?:(?:ช่วย|กรุณา|โปรด)\s*)?(?:สร้าง|ทำ|เขียน)\s*((?:แอ(?:ป|พ)\s*)?เครื่องคิดเลข|(?:แอ(?:ป|พ)|เกม|เว็บไซต์|เว็บ|แดชบอร์ด)[\p{L}\p{M}\d -]{0,34}?|รายการสิ่งที่ต้องทำ)(?:\s*(?:ให้(?:ผม|ฉัน|หน่อย)|หน่อย|ครับ|ค่ะ|นะ))*""",
        RegexOption.IGNORE_CASE,
    )
    private val english = Regex(
        """(?:(?:please|i (?:need|want) (?:you )?to)\s+)?(?:build|make|create|write)\s+(?:me\s+)?(?:a|an|the)\s+((?:[\p{L}\d-]+\s+){0,3}(?:calculator|app|game|dashboard|website|tracker|generator|planner|editor|converter|calendar|catalog|quiz|timer|chatbot))(?:\s+please)?""",
        RegexOption.IGNORE_CASE,
    )
    private val constraints = Regex(
        """ที่(?:มี|ใช้|รองรับ)|สำหรับ|แบบ|โดย|พร้อม|ด้วย|ให้|ออฟไลน์|\b(?:with|without|using|for|and|in|offline|online|ios|android|kotlin|swift|flutter|compose|react|malware|exploit|ransomware|attack|bomb|weapon)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun shouldOffer(newProjectChat: Boolean, canStartFresh: Boolean, hasAttachmentOrSkill: Boolean, prompt: String, replyLanguage: String = "") =
        if (newProjectChat && canStartFresh && !hasAttachmentOrSkill) forPrompt(prompt, replyLanguage) else null

    fun forMessage(userMessageId: String, prompt: String, assistantMessageId: String): Offer? {
        val prefix = PREFIX + userMessageId + ":"
        if (!assistantMessageId.startsWith(prefix)) return null
        return forPrompt(prompt, assistantMessageId.removePrefix(prefix))
    }

    fun forPrompt(prompt: String, replyLanguage: String = ""): Offer? {
        if (prompt.length > 160) return null
        val text = prompt.trim().trimEnd('.', '!', ' ', '。', '！').replace(Regex("""\s+"""), " ")
        val th = thai.matchEntire(text)?.groupValues?.get(1)?.trim()
        val subject = (th ?: english.matchEntire(text)?.groupValues?.get(1)?.trim())
            ?.takeUnless { constraints.containsMatchIn(it) } ?: return null
        val useThai = when (replyLanguage.lowercase().substringBefore('-')) {
            "th" -> true
            "en" -> false
            "", "auto" -> th != null
            else -> return null
        }
        val locale = if (useThai) "th" else "en"
        val offerText = if (useThai) {
            "อยากได้อะไรบ้างคะ? ติ๊กได้หลายข้อ หรือเขียนสิ่งที่ต้องการเพิ่มเติม แล้วกดยืนยัน"
        } else {
            "What would you like to include? Select several options or add your own requirements, then confirm."
        }
        val name = subject.lowercase()
        val kind = when {
            "calculator" in name || "เครื่องคิดเลข" in name -> "calculator"
            name in setOf("website", "เว็บไซต์", "เว็บ") -> "website"
            name in setOf("note app", "notes app", "แอปจดโน้ต", "แอพจดโน้ต") -> "notes"
            name in setOf("todo app", "to-do app", "task tracker", "รายการสิ่งที่ต้องทำ", "แอปจัดการงาน", "แอพจัดการงาน") -> "tasks"
            name in setOf("app", "แอป", "แอพ") -> "app"
            else -> null
        }
        return Offer(offerText, options(kind, subject, useThai), locale)
    }

    fun confirmedPrompt(
        offer: Offer, original: String, checked: Set<Int>, additional: String,
    ): String? {
        val choices = offer.choices.filterIndexed { index, _ -> index in checked }
        val extra = additional.trim().take(2_000)
        if (choices.isEmpty() && extra.isBlank()) return null
        return buildString {
            if (offer.language == "th") appendLine("ช่วยสร้างตามโจทย์นี้:")
            else appendLine("Build according to this brief:")
            appendLine(original.trim().take(160))
            choices.forEach { appendLine("- ${it.draft}") }
            if (extra.isNotBlank()) {
                appendLine(if (offer.language == "th") "เพิ่มเติม:" else "Additional requirements:")
                appendLine(extra)
            }
        }.trim()
    }

    private fun options(kind: String?, subject: String, thai: Boolean): List<Choice> {
        val options = if (thai) when (kind) {
            "calculator" -> listOf("เริ่มแบบพื้นฐาน|เครื่องคิดเลขพื้นฐาน บวก ลบ คูณ หาร และแจ้งเมื่อหารด้วยศูนย์",
                "เครื่องคิดเลขวิทยาศาสตร์|เครื่องคิดเลขวิทยาศาสตร์ที่มีตรีโกณมิติ ราก และวงเล็บ",
                "เครื่องคิดเลขพร้อมประวัติ|เครื่องคิดเลขที่เก็บและเรียกผลเก่ากลับมาได้",
                "เครื่องคิดเลขแปลงหน่วย|เครื่องคิดเลขแปลงหน่วยความยาว น้ำหนัก และอุณหภูมิ",
                "เครื่องคิดเลขการเงิน|เครื่องคิดเลขคำนวณส่วนลด ภาษี และแบ่งบิล")
            "website" -> listOf("หน้าแนะนำแบบพื้นฐาน|เว็บไซต์หน้าเดียวที่มีส่วนแนะนำ จุดเด่น และช่องทางติดต่อ",
                "พอร์ตโฟลิโอ|เว็บไซต์พอร์ตโฟลิโอที่มีผลงาน ประวัติ และช่องทางติดต่อ",
                "แคตตาล็อกสินค้า|เว็บไซต์แคตตาล็อกที่ค้นหาและกรองสินค้าได้โดยไม่รับชำระเงิน",
                "บล็อก|บล็อกที่มีรายการบทความและหมวดหมู่", "หน้าเอกสาร|เว็บไซต์คู่มือที่ค้นหาบทความได้")
            "notes" -> listOf("เริ่มแบบพื้นฐาน|แอปจดโน้ตเพิ่ม แก้ ลบ และเก็บบนเครื่องได้",
                "แท็กและค้นหา|แอปจดโน้ตที่แยกแท็กและค้นหาข้อความได้", "เช็กลิสต์ในโน้ต|แอปจดโน้ตที่แทรกเช็กลิสต์ได้",
                "ไดอารีรายวัน|แอปไดอารีเปิดย้อนหลังจากปฏิทินได้", "Markdown|แอปจดโน้ต Markdown ที่ดูตัวอย่างและส่งออกได้")
            "tasks" -> listOf("เริ่มแบบพื้นฐาน|แอปจัดการงานที่เพิ่ม แก้ และติ๊กงานเสร็จได้",
                "งานตามกำหนดส่ง|แอปงานที่ตั้งวันครบกำหนดและกรองตามวันได้", "บอร์ด Kanban|บอร์ด Kanban สำหรับจัดการสถานะงาน",
                "ติดตามนิสัย|แอปติดตามกิจวัตรรายวันพร้อมปฏิทิน", "จัดลำดับความสำคัญ|แอปงานที่กรองตามความสำคัญและสถานะได้")
            "app" -> listOf("จดโน้ต|แอปจดโน้ตบนเครื่องที่ค้นหาได้", "รายการงาน|แอปรายการงานที่ตั้งความสำคัญและติ๊กเสร็จได้",
                "เครื่องคิดเลข|เครื่องคิดเลขพื้นฐานพร้อมจัดการการหารด้วยศูนย์", "บันทึกรายจ่าย|แอปรายจ่ายแบ่งหมวดหมู่และสรุปรายเดือน",
                "จับเวลา|แอปจับเวลาและนับถอยหลังที่หยุดชั่วคราวได้")
            else -> listOf("เริ่มจากงานหลัก|$subject หน้าเดียวที่ทำงานหลักได้ครบก่อน",
                "ใช้ได้โดยไม่ต่อเน็ต|$subject แบบออฟไลน์และเก็บข้อมูลที่จำเป็นบนเครื่อง",
                "เน้นใช้งานง่ายบนมือถือ|$subject ที่มีปุ่มอ่านง่ายและขั้นตอนใช้งานสั้น",
                "จัดการข้อมูลย้อนหลัง|$subject ที่มีประวัติ ค้นหา และจัดหมวดหมู่ข้อมูล",
                "ทดลองหน้าตาก่อน|ต้นแบบ $subject ด้วยข้อมูลตัวอย่างก่อนเชื่อมข้อมูลจริง")
        } else when (kind) {
            "calculator" -> listOf("Start with the basics|a basic calculator with four arithmetic operations and divide-by-zero handling.",
                "Scientific calculator|a scientific calculator with trigonometry, square roots, and parentheses.",
                "Calculator with history|a calculator that stores and reuses past results.",
                "Unit converter|a unit converter for length, weight, and temperature.",
                "Finance calculator|a calculator for discounts, taxes, and splitting bills.")
            "website" -> listOf("Start with a landing page|a responsive landing page with key benefits and contact details.",
                "Portfolio|a portfolio with work samples and a bio.", "Product catalog|a searchable storefront catalog without payments.",
                "Blog|a blog with posts and categories.", "Documentation|a documentation site with topic navigation and search.")
            "notes" -> listOf("Start with the basics|a locally saved notes app with create, edit, and delete.",
                "Tags and search|a notes app with tags and text search.", "Checklists|a notes app with sortable checklists.",
                "Daily journal|a journal with a calendar for past entries.", "Markdown|a Markdown notes app with preview and .md export.")
            "tasks" -> listOf("Start with the basics|a task list with create, edit, and complete.",
                "Due dates|a task manager with dates and date filtering.", "Kanban board|a board with To Do, Doing, and Done columns.",
                "Habit tracker|a habit tracker with daily check-ins and a calendar.", "Priorities|a task list with priority and status filters.")
            "app" -> listOf("Notes app|a local notes app with search.", "Task list|a list with priorities and a done state.",
                "Calculator|a basic calculator with four arithmetic operations.", "Expense tracker|an expense tracker with categories and monthly totals.",
                "Timer|a stopwatch and countdown timer with pause and reset.")
            else -> listOf("Start with the core task|a one-screen first version of the $subject that handles the main task end to end.",
                "Make it work offline|the $subject so its core function works offline and necessary data stays on the device.",
                "Make it easy to use on mobile|the $subject with a short workflow and readable controls.",
                "Keep a searchable history|the $subject with useful history, search, and categories.",
                "Prototype before connecting data|a prototype of the $subject with sample data before connecting live services.")
        }
        val verb = if (thai) "สร้าง " else "Build "
        return options.map { Choice(it.substringBefore('|'), verb + it.substringAfter('|')) }
    }
}
