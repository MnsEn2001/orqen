package com.orqen.harness.runtime

import com.orqen.harness.model.ProjectType
import java.io.File

/** Inspect the quarantined workspace, not the ZIP filename. Multiple kinds require a choice. */
internal fun zipProjectTypeCandidates(root: File): Set<ProjectType> = buildSet {
    if (findAndroidProjectRoot(root) != null) add(ProjectType.ANDROID)
    if (WebsiteProjectMarkers.detect(root)) add(ProjectType.WEBSITE)
    if (GameProjectMarkers.detect(root) != null) add(ProjectType.GAME)
}
