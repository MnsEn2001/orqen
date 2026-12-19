package com.orqen.harness.cloud

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class CloudStepLogArchiveTest {
    private val target = CloudStepLogTarget(
        CloudRunTimelineTarget("demo", "owner/repo", 77, "sha"),
        2, 88, "Build APK", 7, "Run tests",
    )

    @Test fun returnsEveryLineForSelectedStepAndNothingFromOtherStepsOrJobs() {
        val full = "first error\nfull stack trace\nlast error\n"
        zip(
            "0_Build APK.txt" to "entire job",
            "Build APK/6_Run tests.txt" to "same job different step",
            "Different job/7_Run tests.txt" to "same step different job",
            "Build APK/7_Run tests.txt" to full,
            "Build APK/8_Upload APK.txt" to "next step",
        ) { file -> assertEquals(full, CloudStepLogArchive.read(file, target)) }
    }

    @Test fun missingStepNeverFallsBackToWholeJobOrAdjacentStep() {
        zip("0_Build APK.txt" to "whole job", "Build APK/8_Run tests.txt" to "adjacent") { file ->
            assertTrue(runCatching { CloudStepLogArchive.read(file, target) }.exceptionOrNull() is StepLogUnavailable)
        }
    }

    @Test fun usesSanitizedGitHubArchiveNamesForActionPaths() {
        zip("Android CI Build/9_Run actionscheckout@v4.txt" to "exact") { file ->
            assertEquals("exact", CloudStepLogArchive.read(file,
                target.copy(jobName = "Android CI Build", stepNumber = 9, stepName = "Run actions/checkout@v4")))
        }
    }

    @Test fun oversizedStepFailsRatherThanSilentlyTruncating() {
        zip("Build APK/7_Run tests.txt" to "A".repeat(4 * 1024 * 1024 + 1)) { file ->
            assertTrue(runCatching { CloudStepLogArchive.read(file, target) }.exceptionOrNull() is StepLogSizeLimit)
        }
    }

    @Test fun downloadsExactAttemptWithoutForwardingGitHubTokenToBlob() {
        zip("Build APK/7_Run tests.txt" to "error from the selected step") { fixture ->
            val local = java.net.InetAddress.getByName("127.0.0.1")
            java.net.ServerSocket(0, 2, local).use { server ->
                server.soTimeout = 4_000
                val requests = java.util.concurrent.CopyOnWriteArrayList<List<String>>()
                val responder = kotlin.concurrent.thread(isDaemon = true) {
                    repeat(2) { index ->
                        server.accept().use { socket ->
                            socket.soTimeout = 4_000
                            val input = socket.getInputStream().bufferedReader()
                            requests.add(generateSequence { input.readLine() }.takeWhile(String::isNotBlank).toList())
                            val output = socket.getOutputStream()
                            if (index == 0) {
                                output.write(("HTTP/1.1 302 Found\r\nLocation: http://127.0.0.1:${server.localPort}/blob\r\n" +
                                    "Content-Length: 0\r\nConnection: close\r\n\r\n").toByteArray())
                            } else {
                                val data = fixture.readBytes()
                                output.write(("HTTP/1.1 200 OK\r\nContent-Length: ${data.size}\r\nConnection: close\r\n\r\n").toByteArray())
                                output.write(data)
                            }
                        }
                    }
                }
                val output = File.createTempFile("attempt-download-", ".zip")
                try {
                    val api = GitHubRestApi("http://127.0.0.1:${server.localPort}", readTimeoutMs = 4_000)
                    assertTrue(api.downloadRunAttemptLogs("test-token", "owner/repo", 77, 2, output))
                    assertEquals("error from the selected step", CloudStepLogArchive.read(output, target))
                    responder.join(5_000)
                    assertTrue(requests[0].first().contains("/repos/owner/repo/actions/runs/77/attempts/2/logs"))
                    assertTrue(requests[0].any { it.equals("Authorization: Bearer test-token", ignoreCase = true) })
                    assertFalse(requests[1].any { it.startsWith("Authorization:", ignoreCase = true) })
                } finally {
                    output.delete()
                }
            }
        }
    }

    private fun zip(vararg contents: Pair<String, String>, block: (File) -> Unit) {
        val file = File.createTempFile("step-fixture-", ".zip")
        try {
            ZipOutputStream(file.outputStream()).use { out ->
                contents.forEach { (name, text) ->
                    out.putNextEntry(ZipEntry(name))
                    out.write(text.toByteArray())
                    out.closeEntry()
                }
            }
            block(file)
        } finally {
            file.delete()
        }
    }
}
