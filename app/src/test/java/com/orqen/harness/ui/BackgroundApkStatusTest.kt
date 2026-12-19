package com.orqen.harness.ui

import com.orqen.harness.cloud.CloudBuildStatus
import com.orqen.harness.runtime.AndroidBuildPhase
import com.orqen.harness.runtime.AndroidBuildStage
import org.junit.Assert.assertEquals
import org.junit.Test

class BackgroundApkStatusTest {
    @Test fun completedApkNeverShowsBuildProgressEvenWithOldBusyFlags() {
        assertEquals(BackgroundApkStatus.IDLE, backgroundApkStatus(
            localBusy = true,
            localPhase = AndroidBuildPhase.SUCCEEDED,
            localStage = AndroidBuildStage.COMPLETE,
            localFinished = true,
            cloudBusy = true,
            cloudStatus = CloudBuildStatus.BUILDING_APK,
            cloudRecordStatus = CloudBuildStatus.SUCCEEDED,
        ))
    }

    @Test fun cloudDownloadStillCountsAsWorkBeforeTheArtifactIsReady() {
        assertEquals(BackgroundApkStatus.BUILDING, backgroundApkStatus(
            localBusy = false,
            localPhase = AndroidBuildPhase.IDLE,
            localStage = AndroidBuildStage.IDLE,
            localFinished = false,
            cloudBusy = true,
            cloudStatus = CloudBuildStatus.DOWNLOADING_APK,
            cloudRecordStatus = CloudBuildStatus.DOWNLOADING_APK,
        ))
    }

    @Test fun staleCloudRecordWithoutAnObserverDoesNotPresentASpinner() {
        assertEquals(BackgroundApkStatus.IDLE, backgroundApkStatus(
            false, AndroidBuildPhase.IDLE, AndroidBuildStage.IDLE, false,
            cloudBusy = false, cloudStatus = CloudBuildStatus.BUILDING_APK,
            cloudRecordStatus = CloudBuildStatus.BUILDING_APK,
        ))
    }

    @Test fun installerHandoffIsNotABuild() {
        assertEquals(BackgroundApkStatus.INSTALLING, backgroundApkStatus(
            true, AndroidBuildPhase.BUILDING, AndroidBuildStage.INSTALLING, false, installerPending = true,
        ))
    }

    @Test fun genuinelyRunningLocalGradleStillShowsProgress() {
        assertEquals(BackgroundApkStatus.BUILDING, backgroundApkStatus(
            true, AndroidBuildPhase.BUILDING, AndroidBuildStage.COMPILING, false,
        ))
    }
}
