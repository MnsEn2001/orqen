package com.orqen.harness.ui

import com.orqen.harness.cloud.CloudBuildRecord
import com.orqen.harness.cloud.CloudBuildStatus
import com.orqen.harness.cloud.CloudBuildStatus.*
import org.junit.Assert.*
import org.junit.Test

class AndroidBuildDashboardStateTest {
    private fun record(status: CloudBuildStatus, start: Long, updated: Long, project: String = "one") =
        CloudBuildRecord(projectId = project, status = status, startedAtMillis = start, updatedAtMillis = updated)

    @Test fun aFailureCannotBeReplacedByAnOlderSuccessOrOtherProject() {
        val failure = record(FAILED, 200, 250)
        assertEquals(failure, latestAndroidBuildRecord("one", record(SUCCEEDED, 100, 150), listOf(
            record(SUCCEEDED, 300, 400, "other"), failure,
        )))
    }

    @Test fun terminalRecordWinsTimestampTieThenANewRetryReplacesIt() {
        val failed = record(FAILED, 200, 250)
        assertEquals(failed, latestAndroidBuildRecord("one", record(BUILDING_APK, 200, 250), listOf(failed)))
        val retry = record(BUILDING_APK, 300, 301)
        assertEquals(retry, latestAndroidBuildRecord("one", retry, listOf(failed)))
    }

    @Test fun refreshingAnOldCloudResultDoesNotReplaceANewerCloudAttempt() {
        val new = record(BUILDING_APK, 300, 301)
        val oldRefreshed = record(SUCCEEDED, 100, 500)
        assertEquals(new, latestAndroidBuildRecord("one", new, listOf(oldRefreshed)))
    }

    @Test fun refreshingCloudResultDoesNotOverrideNewerExplicitLocalAttempt() {
        val old = record(SUCCEEDED, 100, 500)
        assertFalse(preferAndroidCloudBuild(old, true, BUILDING_APK, 400))
        assertFalse(preferAndroidCloudBuild(old, true, FAILED, 400))
        assertFalse(preferAndroidCloudBuild(old, false, SUCCEEDED, 400))
    }

    @Test fun keepLatestCloudFailureWhenLocalProbeReturnsIdle() {
        assertTrue(preferAndroidCloudBuild(record(FAILED, 200, 300), false, IDLE, null))
        assertTrue(preferAndroidCloudBuild(record(FAILED, 200, 300), false, SUCCEEDED, 100))
    }

    @Test fun gitHubDefaultDoesNotMaskLocalOnlyResult() {
        assertFalse(preferAndroidCloudBuild(null, true, SUCCEEDED, 400))
        assertTrue(preferAndroidCloudBuild(null, true, IDLE, null))
    }
}
