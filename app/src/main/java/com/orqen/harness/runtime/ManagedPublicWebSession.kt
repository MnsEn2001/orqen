package com.orqen.harness.runtime

import com.orqen.harness.browser.PublicWebReader
import com.orqen.harness.model.RuntimeEvent
import org.json.JSONObject

/** Keeps the public read lane outside the managed session coroutine and its file permissions. */
internal class ManagedPublicWebSession(
    initialUserText: String,
    private val sessionId: String,
    private val emit: suspend (RuntimeEvent) -> Unit,
) {
    private val requests = arrayListOf(initialUserText)
    private var calls = 0
    private val read = hashSetOf<String>()

    fun addSteering(messages: List<String>) {
        requests.addAll(messages.take(8).map { it.substringBefore("<quoted_chat>") })
    }

    fun definition(): JSONObject = JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", PublicWebReader.TOOL)
            .put("description", "Read a public page without signing in. Supply the exact URL the user provided, or the exact Android package ID if the user mentioned Google Play. Returns a bounded text excerpt and citation URL. If the user gave neither, ask for it. This does not install, open or test a native app.")
            .put("parameters", JSONObject().put("type", "object").put("additionalProperties", false)
                .put("properties", JSONObject()
                    .put("url", JSONObject().put("type", "string"))
                    .put("package_id", JSONObject().put("type", "string")))))

    suspend fun call(raw: String): Pair<Boolean, String> {
        val args = if (raw.length <= 1000) runCatching { JSONObject(raw) }.getOrNull() else null
        val url = args?.opt("url")
        val packageId = args?.opt("package_id")
        val target = if (args != null && (url == null || url is String) &&
            (packageId == null || packageId is String) &&
            args.keys().asSequence().all { it == "url" || it == "package_id" })
            PublicWebReader.target(url as? String, packageId as? String) else null
        if (target == null) return false to "Provide one valid public HTTPS URL or a Google Play package ID."
        if (requests.none { PublicWebReader.authorizes(it, target) }) {
            return false to "Public page not requested. Ask the user for the exact URL or Google Play package ID."
        }
        if (calls >= 4) return false to "Public page reading limit reached for this run."
        calls++
        val name = PublicWebReader.TOOL
        emit(RuntimeEvent.ToolStarted(sessionId, name, target.host))
        val page = PublicWebReader.read(target)
        val first = page.ok && read.add(target.toString())
        emit(RuntimeEvent.ToolCompleted(sessionId, name,
            if (page.ok) "Read public page: ${target.host}" else "Public page could not be read.",
            succeeded = page.ok))
        return first to page.output
    }
}
