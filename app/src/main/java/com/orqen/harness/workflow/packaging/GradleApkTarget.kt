package com.orqen.harness.workflow.packaging

import com.orqen.harness.cloud.AndroidWorkflowTemplate
import java.io.File

/** Shared packaging adapter: validating a Gradle root does not choose the workspace workflow. */
internal object GradleApkTarget {
    fun isAvailable(root: File): Boolean = runCatching {
        // A nested sample's Gradle module is not a build target of this root. Select
        // the mobile subfolder first if its settings/build are housed separately.
        val gradleRoot = listOf("settings.gradle", "settings.gradle.kts", "settings.gradle.dcl",
            "build.gradle", "build.gradle.kts").any { name ->
            java.nio.file.Files.isRegularFile(File(root, name).toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
        }
        gradleRoot && AndroidWorkflowTemplate.detect(root)?.let { plan ->
            val base = root.canonicalFile
            val module = File(base, plan.modulePath)
            val settings = listOf("settings.gradle", "settings.gradle.kts", "settings.gradle.dcl")
            module.canonicalFile == module && module.toPath().startsWith(base.toPath()) &&
                generateSequence(module) { it.parentFile }.takeWhile { it != base }
                    .none { folder -> settings.any { name -> File(folder, name).exists() } }
        } == true
    }.getOrDefault(false)
}
