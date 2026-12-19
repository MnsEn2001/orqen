package com.orqen.harness.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class GitCommitAndPushScriptTest {
    @get:Rule val temp = TemporaryFolder()

    private fun run(dir: File, vararg command: String, env: Map<String, String> = emptyMap()): Pair<Int, String> {
        val process = ProcessBuilder(*command).directory(dir).redirectErrorStream(true)
            .apply { environment().putAll(env) }.start()
        val output = process.inputStream.bufferedReader().readText()
        return process.waitFor() to output
    }

    @Test
    fun `manual commit keeps quoted text and pushes to origin`() {
        val manual = "Fix: it's \"quoted\" \$(rm -rf /)"
        verifyCommitPush(requireNotNull(resolveGitCommitMessage(false, "Ignored", manual)), manual)
    }

    @Test
    fun `automatic commit uses preview and pushes to origin`() {
        val preview = "Update ${gitCommitProjectLabel("Example\nProject")} from Orqen"
        verifyCommitPush(requireNotNull(resolveGitCommitMessage(true, preview, "Ignored")), "Update Example Project from Orqen")
    }

    private fun verifyCommitPush(message: String, expectedLog: String) {
        assumeTrue(File("/usr/bin/git").canExecute() && File("/bin/bash").canExecute())
        val remote = temp.newFolder("remote.git")
        run(remote, "git", "init", "--bare", "-q")
        val work = temp.newFolder("work")
        run(work, "git", "init", "-q")
        run(work, "git", "remote", "add", "origin", remote.absolutePath)
        File(work, "hello.txt").writeText("hi")
        File(work, ".orqen/imports").mkdirs()
        File(work, ".orqen/imports/original.zip").writeText("not for publication")
        val script = File(temp.root, "push.sh").apply {
            writeText(gitCommitAndPushScript(message, "/nonexistent/gh"))
        }
        val isolated = mapOf("HOME" to temp.root.absolutePath, "GIT_CONFIG_NOSYSTEM" to "1")
        val (exit, output) = run(work, "/bin/bash", script.absolutePath, env = isolated)
        assertEquals(output, 0, exit)
        val (_, log) = run(remote, "git", "log", "--all", "--format=%s")
        assertEquals(expectedLog, log.trim())
        val (_, publishedFiles) = run(remote, "git", "log", "--all", "--name-only", "--format=")
        assertTrue("hello.txt" in publishedFiles)
        assertTrue(".orqen/imports" !in publishedFiles)

        val (secondExit, secondOutput) = run(work, "/bin/bash", script.absolutePath, env = isolated)
        assertEquals(secondOutput, 0, secondExit)
        assertTrue(secondOutput.contains("Nothing new to commit."))
    }
}
