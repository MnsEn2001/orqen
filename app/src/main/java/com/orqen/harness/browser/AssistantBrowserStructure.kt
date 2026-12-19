package com.orqen.harness.browser

import org.json.JSONArray
import org.json.JSONObject

/** Counts, not contents. Never passes raw renderer output, attributes, DOM text or values onward. */
internal object AssistantBrowserStructure {
    private const val MAX_NODES = 2_000
    private val categories = listOf(
        "headings", "links", "buttons", "forms", "fields", "images", "frames",
    )

    fun script(url: String): String = """
        (() => {
          if (window.location.href !== ${JSONObject.quote(url)} || !document.documentElement) return null;
          const walker = document.createTreeWalker(document.documentElement, 1);
          const counts = [0,0,0,0,0,0,0];
          let node = walker.currentNode;
          let seen = 0;
          while (node && seen < $MAX_NODES) {
            switch (node.tagName) {
              case "H1": case "H2": case "H3": case "H4": case "H5": case "H6": counts[0]++; break;
              case "A": counts[1]++; break;
              case "BUTTON": counts[2]++; break;
              case "FORM": counts[3]++; break;
              case "INPUT": case "TEXTAREA": case "SELECT": counts[4]++; break;
              case "IMG": counts[5]++; break;
              case "IFRAME": counts[6]++; break;
            }
            seen++;
            node = walker.nextNode();
          }
          return [seen, node !== null, ...counts];
        })()
    """.trimIndent()

    fun decode(raw: String?): JSONObject? {
        if (raw == null || raw.length > 120) return null
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        if (array.length() != categories.size + 2) return null
        val seen = (array.opt(0) as? Int)?.takeIf { it in 1..MAX_NODES } ?: return null
        val capped = array.opt(1) as? Boolean ?: return null
        if (capped && seen != MAX_NODES) return null
        var total = 0
        val result = JSONObject().put("elements_sampled", seen).put("sample_capped", capped)
        for ((index, key) in categories.withIndex()) {
            val count = (array.opt(index + 2) as? Int)?.takeIf { it in 0..seen } ?: return null
            total += count
            result.put(key, count)
        }
        return result.takeIf { total <= seen }
    }
}
