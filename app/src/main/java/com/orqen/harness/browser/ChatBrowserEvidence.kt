package com.orqen.harness.browser

import java.net.URI

/** User-requested, read-only active-tab evidence. No navigation, form input, saved sessions, or tools. */
internal object ChatBrowserEvidence {
    private val verbs = Regex("""\b(?:read|inspect|check|summarize|summarise|look at)\b|ดู|ตรวจ|เช็ก|เช็ค|อ่าน|สรุป""", RegexOption.IGNORE_CASE)
    private val active = Regex("""(?:current|open|active|this) (?:web )?(?:page|tab)|browser page|หน้าเว็บ(?:นี้|ที่เปิด)|(?:หน้า|แท็บ)ที่เปิด|หน้า(?:เว็บ)?ในเบราว์เซอร์""", RegexOption.IGNORE_CASE)
    private val url = Regex("""https?://[^\s<>]+"?""", RegexOption.IGNORE_CASE)
    private val sensitivePath = Regex("""/(?:login|signin|sign-in|oauth|authorize|checkout|password|payments?)(?:/|$)""", RegexOption.IGNORE_CASE)

    private val interactiveVerb = Regex(
        """ทดสอบ|ลอง\s*(?:กด|คลิก|ใช้งาน|ทดลอง)|กดปุ่ม|คลิกปุ่ม|วัดขนาด|ตรวจขนาด|\b(?:test|click|measure|resize)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val interfaceScope = Regex(
        """หน้าจอ|หน้าเว็บ|เบราว์เซอร์|ปุ่ม|ฟอร์ม|\b(?:ui|browser|website|web app|viewport|button|form)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val hypothetical = Regex("""^(?:ถ้า|สมมติ|อธิบาย|ขอแผน|what if|how would|explain)""", RegexOption.IGNORE_CASE)

    const val LIVE_QA_MARKER = "Test in this project's existing Orqen Browser with the browser tools."
    private val visualIntent = Regex("""ภาพหน้าจอ|ดูสี|ตรวจสี|ซ้อนกัน|เทียบเลย์เอาต์|screenshot|visual review|overlap|color review""", RegexOption.IGNORE_CASE)
    private val visualRequest = Regex("""ช่วย|ขอ|ตรวจ|ทดสอบ|ดู|check|test|review|inspect""", RegexOption.IGNORE_CASE)

    fun nativeClaudeImagePath(provider: com.orqen.harness.model.ProviderProfile): Boolean {
        if (provider.kind != com.orqen.harness.model.ProviderKind.CLAUDE) return false
        val model = provider.model.trim().lowercase()
        return model.isBlank() || model in setOf("sonnet", "opus", "haiku", "default") ||
            Regex("^claude-(?:3|sonnet-4|opus-4|haiku-4)(?:[.-]|$)").containsMatchIn(model)
    }

    fun visualReviewRequested(prompt: String): Boolean {
        val text = prompt.trim()
        return text.length in 4..1200 && !hypothetical.containsMatchIn(text) &&
            visualIntent.containsMatchIn(text) && visualRequest.containsMatchIn(text)
    }

    fun interactiveTestRequested(prompt: String): Boolean {
        val text = prompt.trim()
        return text.length in 4..700 && !hypothetical.containsMatchIn(text) &&
            interactiveVerb.containsMatchIn(text) && interfaceScope.containsMatchIn(text)
    }

    fun requested(prompt: String): Boolean {
        val t = prompt.trim()
        if (t.startsWith("/inspect-browser", ignoreCase = true)) return true
        return !interactiveTestRequested(t) && !visualReviewRequested(t) && (t.length in 4..500 && verbs.containsMatchIn(t) && active.containsMatchIn(t))
    }

    fun consentedOrigin(value: String): String? {
        val parsed = runCatching { URI(value) }.getOrNull() ?: return null
        if (parsed.rawUserInfo != null || parsed.host.isNullOrBlank() || sensitivePath.containsMatchIn(parsed.path.orEmpty())) return null
        if (BrowserSecurityPolicy.decideNavigation(value) != BrowserNavigationDecision.ALLOW_IN_WEBVIEW) return null
        return URI(parsed.scheme, null, parsed.host, parsed.port, null, null, null).toASCIIString()
    }

    fun matchesRequestedPage(prompt: String, actual: String): Boolean =
        url.findAll(prompt).all { it.value.trimEnd('.', ',', ')', ']', '"') == actual }

    // Only text the page actually displays. No credentials, input field values, links, HTML,
    // scripts, forms, cookies, local/session storage, hidden elements, or account dialogs.
    val readVisibleScript = """
        (function () {
          if (document.readyState === 'loading' || !document.body) return null;
          if (document.querySelector('input[type=password], input[autocomplete=one-time-code]')) return null;
          const rows = [];
          const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_ELEMENT);
          for (let el = walker.nextNode(), n = 0; el && n < 1800 && rows.length < 16; el = walker.nextNode(), n++) {
            if (!el.matches('h1,h2,h3,p,li') || el.closest('form,[role=dialog],[hidden],[aria-hidden=true],[contenteditable]')) continue;
            const style = getComputedStyle(el);
            if (!el.getClientRects().length || style.visibility !== 'visible' || style.display === 'none' || Number(style.opacity) === 0) continue;
            const text = (el.innerText || '').trim().slice(0, 220);
            if (text) rows.push(text);
          }
          return JSON.stringify({url: location.href, title: document.title.slice(0, 120), rows});
        })();
    """.trimIndent()

    fun redactVisible(text: String): String {
        val normal = BrowserSecurityPolicy.redactSecrets(text)
        return normal.replace(Regex("""(?i)\b(?:sk-(?:proj-)?[A-Za-z0-9_-]{12,}|gh[pousr]_[A-Za-z0-9]{12,}|github_pat_[A-Za-z0-9_]{12,}|oc_sk_[A-Za-z0-9_-]{10,})\b"""), "[REDACTED]")
            .replace(Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}"""), "[EMAIL]")
            .replace(Regex("""https?://[^\s<>]+""", RegexOption.IGNORE_CASE)) {
                runCatching { URI(it.value) }.getOrNull()?.let { uri -> consentedOrigin(uri.toString()) } ?: "[URL]"
            }
            .replace(Regex("""(?i)\b(?:\d[ -]?){13,19}\b"""), "[NUMBER]")
    }
}
