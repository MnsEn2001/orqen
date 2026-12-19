package com.orqen.harness.cloud

import com.orqen.harness.runtime.GameProjectStarter
import com.orqen.harness.runtime.GodotAndroidStarter
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class GodotBuildMonitorTest {
    @get:Rule val temp = TemporaryFolder()
    private val head = "a".repeat(40)
    private val old = "b".repeat(40)
    private val repo = ProjectRepository("p", "owner/game", "", "", defaultBranch = "develop", lastPushedSha = head)

    @Test fun onlyGodotWorkspacesWithARealWorkflowGetTheGameBuildButton() {
        val androidGodot = temp.newFolder()
        GameProjectStarter.create(androidGodot, "Game", true, "dev.orqen.game")
        assertTrue(GodotBuildMonitor.isAvailable(androidGodot))

        val regularGodot = temp.newFolder()
        GameProjectStarter.create(regularGodot, "Game", true)
        assertFalse(GodotBuildMonitor.isAvailable(regularGodot))
        val linked = regularGodot.resolve(GodotAndroidStarter.WORKFLOW_PATH)
        linked.parentFile.mkdirs()
        Files.createSymbolicLink(linked.toPath(), androidGodot.resolve(GodotAndroidStarter.WORKFLOW_PATH).toPath())
        assertFalse(GodotBuildMonitor.isAvailable(regularGodot))

        val web = temp.newFolder()
        GameProjectStarter.create(web, "Web Game", false)
        assertFalse(GodotBuildMonitor.isAvailable(web))
    }

    @Test fun onlyTheExactWorkflowAndCommitAreShownAndLatestAttemptWins() {
        val runs = listOf(
            run(40, 9, head),
            run(41, 9, old),
            run(42, 10, head),
            run(40, 9, head, 2),
        )
        val status = GodotBuildMonitor.find(api(runs), "fake", repo)
        assertEquals(40L, status.run?.id)
        assertEquals(2, status.run?.runAttempt)
        assertEquals(head, status.trackedCommit)
    }

    @Test fun olderBuildCanBeReadWithoutClaimingItMatchesThePushedCommit() {
        val status = GodotBuildMonitor.find(api(listOf(run(40, 9, old))), "fake", repo)
        assertTrue(status.workflowPublished)
        assertEquals(head, status.trackedCommit)
        assertEquals(old, status.run?.headSha)
        assertTrue(status.showsOlderRun)
    }

    @Test fun workflowCanBePresentWithoutAnyRun() {
        val status = GodotBuildMonitor.find(api(emptyList()), "fake", repo)
        assertTrue(status.workflowPublished)
        assertEquals(head, status.trackedCommit)
        assertNull(status.run)
        assertFalse(status.showsOlderRun)
    }

    @Test fun remoteDefaultBranchCanBeInspectedWhenNoPushHasBeenTracked() {
        val status = GodotBuildMonitor.find(
            api(listOf(run(40, 9, old), run(41, 10, head))), "fake", repo.copy(lastPushedSha = null),
        )
        assertEquals(old, status.run?.headSha)
        assertNull(status.trackedCommit)
    }

    @Test fun workflowNotPublishedIsNotMistakenForAnEmptyBuildRun() {
        val status = GodotBuildMonitor.find(api(emptyList(), null), "fake", repo)
        assertFalse(status.workflowPublished)
        assertNull(status.run)
    }

    private fun run(id: Long, workflow: Long, sha: String, attempt: Int = 1) =
        GitHubWorkflowRun(id, workflow, id.toInt(), sha, "completed", "success", "", runAttempt = attempt)

    private fun api(runs: List<GitHubWorkflowRun>, workflow: Long? = 9L) = object : GitHubApi by GitHubRestApi() {
        override fun workflowId(token: String, fullName: String, workflowPath: String): Long? {
            assertEquals("owner/game", fullName)
            assertEquals(".github/workflows/godot-android.yml", workflowPath)
            return workflow
        }

        override fun workflowRuns(token: String, fullName: String, workflowId: Long?, headSha: String): List<GitHubWorkflowRun> {
            assertEquals("owner/game", fullName)
            assertEquals(9L, workflowId)
            assertEquals(head, headSha)
            return runs
        }

        override fun latestWorkflowRuns(token: String, fullName: String, workflowId: Long?, branch: String?): List<GitHubWorkflowRun> {
            assertEquals("owner/game", fullName)
            assertEquals(9L, workflowId)
            assertEquals("develop", branch)
            return runs
        }
    }
}
