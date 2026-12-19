package com.orqen.harness.voice

import android.content.Context
import java.text.Normalizer
import java.util.Locale

/** Standby phrases are local settings, never privileged prefixes or remote transcript entries. */
internal object CallWakePhrases {
    const val MAX_CUSTOM = 8
    const val MAX_LENGTH = 36
    val defaultsThai = listOf("ออแคน", "ฮัลโหล", "สวัสดี", "ยังอยู่ไหม", "ได้ยินไหม")
    val defaultsEnglish = listOf("Orqen", "Hello", "Hi", "Are you there?", "Can you hear me?")
    private val defaultKeys = (defaultsThai + defaultsEnglish +
        listOf("ออร์เคน", "ออลแคน", "ออเค็น", "All can", "ฮัลโล", "ฮาโหล", "อยู่ไหม", "ยังอยู่มั้ย", "ได้ยินมั้ย"))
        .map(::key).toSet()

    fun key(text: String): String {
        val clean = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim()
        return if (clean.all { it in '\u0e00'..'\u0e7f' || it == ' ' }) clean.replace(" ", "") else clean
    }

    fun matches(text: String, custom: Collection<String> = emptyList()): Boolean {
        if (text.length > MAX_LENGTH + 20) return false
        val normalized = key(text)
        val keys = defaultKeys + custom.map(::key).filter(String::isNotEmpty)
        if (normalized.isEmpty()) return false
        if (normalized in keys) return true
        return listOf("นะครับ", "นะคะ", "ครับ", "ค่ะ", "คะ").any { suffix ->
            normalized.endsWith(suffix) && normalized.removeSuffix(suffix).trimEnd() in keys
        }
    }

    fun clean(input: String): String? = input.trim().replace(Regex("\\s+"), " ")
        .takeIf { it.length in 2..MAX_LENGTH && it.any(Char::isLetter) &&
            it.none { char -> char.isISOControl() || Character.getType(char) == Character.FORMAT.toInt() } }

    fun custom(context: Context): List<String> = prefs(context).getStringSet(KEY, emptySet()).orEmpty()
        .mapNotNull(::clean).distinctBy(::key).sortedBy(::key).take(MAX_CUSTOM)

    fun save(context: Context, phrases: List<String>): Boolean {
        if (phrases.size > MAX_CUSTOM) return false
        val clean = phrases.map { clean(it) ?: return false }
        if (clean.distinctBy(::key).size != clean.size || clean.any { standbyCallAddress(it) != null }) return false
        return prefs(context).edit().putStringSet(KEY, clean.toSet()).commit()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("orqen_call_setup", Context.MODE_PRIVATE)
    private const val KEY = "custom_wake_phrases_v1"
}
