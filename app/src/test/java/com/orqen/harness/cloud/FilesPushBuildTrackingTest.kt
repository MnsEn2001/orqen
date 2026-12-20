package com.orqen.harness.cloud

import org.junit.Assert.*
import org.junit.Test

class FilesPushBuildTrackingTest {
    private val head = "a".repeat(40)
    private val remote = GitHubRepositoryInfo("owner/sample", "https://github.com/owner/sample",
        "https://github.com/owner/sample.git", "main", true, "owner")
    private val target = FilesPushDestination("owner/sample", "main")

    @Test fun verifiesExactRemoteHeadAndDefaultBranch() {
        fun track(destination: FilesPushDestination = target, sha: String? = head) =
            FilesPushBuildTracking.repository("project-1", null, destination, head, remote, sha)
        assertEquals(head, track()?.lastPushedSha)
        assertNull(track(sha = "b".repeat(40)))
        assertNull(track(sha = head.take(7)))
        assertNull(track(sha = null))
        assertNull(track(target.copy(branch = "feature")))
        assertNull(track(target.copy(repository = "owner/wrong")))
    }

    @Test fun cannotRelinkProjectOrReuseOtherProjectsBuild() {
        val repository = requireNotNull(FilesPushBuildTracking.repository("project-1", null, target, head, remote, head))
        assertNull(FilesPushBuildTracking.repository("project-2", repository, target, head, remote, head))
        assertNull(FilesPushBuildTracking.repository("project-1", repository.copy(fullName = "owner/other"), target, head, remote, head))
        val previous = CloudBuildRecord("project-2", status = CloudBuildStatus.SUCCEEDED,
            apkPath = "old.apk", runId = 9, headSha = head)
        val observed = FilesPushBuildTracking.begin(repository, previous)
        assertEquals("project-1", observed.projectId)
        assertEquals(CloudBuildStatus.WAITING_FOR_ACTIONS, observed.status)
        assertTrue(observed.filesPushObserved)
        assertNull(observed.apkPath)
        assertNull(observed.runId)
    }

    @Test fun observerCannotAdoptAnotherProjectBranchWorkflowOrCommit() {
        val repo = requireNotNull(FilesPushBuildTracking.repository("project-1", null, target, head, remote, head))
        assertTrue(FilesPushBuildTracking.sameBuild(repo, repo.copy(fullName = repo.fullName.uppercase())))
        assertFalse(FilesPushBuildTracking.sameBuild(repo, repo.copy(projectId = "project-2")))
        assertFalse(FilesPushBuildTracking.sameBuild(repo, repo.copy(defaultBranch = "release")))
        assertFalse(FilesPushBuildTracking.sameBuild(repo, repo.copy(workflowFile = ".github/workflows/other.yml")))
        assertFalse(FilesPushBuildTracking.sameBuild(repo, repo.copy(lastPushedSha = "b".repeat(40))))
        assertFalse(FilesPushBuildTracking.sameBuild(repo, repo.copy(lastPushedSha = null)))
    }

    @Test fun repeatedPushKeepsExistingRunAndNewShaClearsOldArtifact() {
        val repository = requireNotNull(FilesPushBuildTracking.repository("project-1", null, target, head, remote, head))
        val watched = FilesPushBuildTracking.begin(repository, null)
            .copy(runId = 7L, status = CloudBuildStatus.SUCCEEDED, apkPath = "last.apk")
        assertSame(watched, FilesPushBuildTracking.begin(repository, watched))
        val next = FilesPushBuildTracking.begin(repository.copy(lastPushedSha = "c".repeat(40)), watched)
        assertNull(next.runId)
        assertNull(next.apkPath)
        assertTrue(CloudBuildStore.parseRecordJson(CloudBuildStore.encodeRecordJson(next)).filesPushObserved)
    }
}
