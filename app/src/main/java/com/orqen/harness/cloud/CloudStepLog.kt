package com.orqen.harness.cloud

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

data class CloudStepLogTarget(
    val run: CloudRunTimelineTarget,
    val attempt: Int,
    val jobId: Long,
    val jobName: String,
    val stepNumber: Int,
    val stepName: String,
)

class StepLogUnavailable : IOException("GitHub has not provided a separate log for this step")
class StepLogSizeLimit : IOException("The log is too large to open safely")

internal object CloudStepLogArchive {
    const val MAX_ARCHIVE_BYTES = 64L * 1024 * 1024
    private const val MAX_STEP_BYTES = 4 * 1024 * 1024
    const val MAX_CLIPBOARD_CHARS = 200_000
    private val filenameDisallowed = Regex("""[\\/:*?"<>|]""")

    fun nameKey(name: String): String = filenameDisallowed.replace(name, "").trim()

    /**
     * The GitHub run-attempt archive contains <job>/<number>_<step>.txt entries.
     * Match all three fields; never substitute an adjacent step or the full job.
     */
    fun read(file: File, target: CloudStepLogTarget): String {
        val folder = nameKey(target.jobName)
        val step = nameKey(target.stepName)
        if (folder.isEmpty() || step.isEmpty() || target.stepNumber <= 0) throw StepLogUnavailable()
        return ZipFile(file).use { zip ->
            val candidates = zip.entries().asSequence().filter { entry ->
                if (entry.isDirectory) return@filter false
                val path = entry.name.split('/')
                if (path.size != 2 || path[0] != folder || !path[1].endsWith(".txt", ignoreCase = true)) return@filter false
                val leaf = path[1].dropLast(4)
                leaf.substringBefore('_').toIntOrNull() == target.stepNumber &&
                    leaf.substringAfter('_', missingDelimiterValue = "") == step
            }.take(2).toList()
            val selected = candidates.singleOrNull() ?: throw StepLogUnavailable()
            if (selected.size > MAX_STEP_BYTES) throw StepLogSizeLimit()
            val raw = zip.getInputStream(selected).use { input ->
                val bytes = ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val size = input.read(buffer)
                    if (size < 0) break
                    if (bytes.size() + size > MAX_STEP_BYTES) throw StepLogSizeLimit()
                    bytes.write(buffer, 0, size)
                }
                bytes.toByteArray().decodeToString()
            }
            raw.takeIf(String::isNotBlank) ?: throw StepLogUnavailable()
        }
    }
}
