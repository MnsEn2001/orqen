package com.orqen.harness.cloud

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProjectPublisherTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private class FakeGit(private val files: List<String>) : GitRunner {
        val commands = mutableListOf<List<String>>()
        var remote: String? = null
        var initialized = false
        var commits = 0
        var pushes = 0
        var head = "1".repeat(40)
        var pushFailure: String? = null
        var pushReport = ""
        var trackedPrivate = ""
        private val staged = linkedSetOf<String>()

        override fun run(
            root: File,
            guestPath: String,
            arguments: List<String>,
            environment: Map<String, String>,
        ): GitCommandResult {
            commands += arguments
            return when {
                "init" in arguments -> {
                    initialized = true
                    File(root, ".git").mkdirs()
                    ok()
                }
                "symbolic-ref" in arguments -> ok()
                "remote" in arguments && "get-url" in arguments ->
                    remote?.let { GitCommandResult(0, "$it\n") }
                        ?: GitCommandResult(2, "error: No such remote 'origin'")
                "remote" in arguments && "add" in arguments -> {
                    remote = arguments.last()
                    ok()
                }
                "add" in arguments -> {
                    staged.addAll(files)
                    ok()
                }
                "ls-files" in arguments -> ok(if (".orqen/imports/" in arguments) "" else trackedPrivate)
                "diff" in arguments -> {
                    val text = staged.joinToString("\u0000")
                    ok(if (text.isEmpty()) "" else "$text\u0000")
                }
                "reset" in arguments -> {
                    staged.remove(arguments.last())
                    ok()
                }
                "commit" in arguments -> {
                    commits++
                    head = (head.last() + 1).toString().repeat(40)
                    ok()
                }
                "push" in arguments -> {
                    val failure = pushFailure
                    if (failure != null) {
                        GitCommandResult(1, failure)
                    } else {
                        pushes++
                        ok(pushReport)
                    }
                }
                "rev-parse" in arguments -> ok("$head\n")
                "status" in arguments -> ok("")
                else -> ok()
            }
        }

        private fun ok(output: String = "") = GitCommandResult(0, output)
    }

    @Test
    fun initialisesRepositoryConfiguresOriginAndPushesToMainWithoutForce() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("workspace")
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val publisher = ProjectPublisher(root, "/workspace/demo", git)

        publisher.prepareRepository("https://github.com/owner/demo.git", "main", "workflow")
        val (sha, changed) = publisher.publish("feat: build the app", "main")

        assertTrue(git.initialized)
        assertEquals("https://github.com/owner/demo.git", git.remote)
        assertTrue(changed)
        assertEquals(1, git.commits)
        assertEquals(sha, git.head)
        val push = git.commands.last { "push" in it }
        assertEquals(listOf("push", "--porcelain", "origin", "HEAD:refs/heads/main"), push)
        assertTrue(push.none { it == "-f" || it == "--force" || it == "--force-with-lease" })
        val commit = git.commands.last { "commit" in it }
        assertTrue(commit.contains("user.name=Orqen") || commit.contains("-c"))
        assertEquals("workflow", File(root, ".github/workflows/gradle-build.yml").readText())
        assertFalse(File(root, AndroidWorkflowTemplate.WORKFLOW_PATH).exists())
        assertTrue(File(root, ".gitignore").readText().contains(".orqen/artifacts/"))
    }

    @Test
    fun recognizesPermissionRejectionAndReusesCommitOnSuccessfulRetry() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("retry")
        val git = FakeGit(emptyList())
        val publisher = ProjectPublisher(root, "/workspace/demo", git)
        publisher.prepareRepository("https://github.com/owner/demo.git", "custom", "workflow")
        git.pushFailure = "refusing to allow an OAuth App to create or update workflow .github/workflows/android-build.yml without workflow scope"
        val error = runCatching { publisher.publish("build", "custom") }.exceptionOrNull()
        assertTrue(error is WorkflowWritePermissionException)
        git.pushFailure = null
        git.pushReport = "*\tHEAD:refs/heads/custom\t[new branch]"
        val (sha, changed) = publisher.publish("retry", "custom")
        assertEquals(git.head, sha)
        assertTrue(changed)
        assertEquals(0, git.commits)
        git.pushReport = "=\tHEAD:refs/heads/custom\t[up to date]"
        assertFalse(publisher.publish("already published", "custom").second)
    }

    @Test
    fun freshRepositoryPushDoesNotCreateWorkflowOrAllowAnAutomaticBuild() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("initialPush")
        val git = FakeGit(emptyList())
        val publisher = ProjectPublisher(root, "/workspace/new", git)
        publisher.prepareRepository("https://github.com/owner/demo.git", "main")
        val (_, pushed) = publisher.publish("Initial project", "main", initialPushOnly = true)
        assertTrue(pushed)
        assertTrue(git.initialized)
        assertFalse(File(root, AndroidWorkflowTemplate.WORKFLOW_PATH).exists())
        assertFalse(File(root, AndroidWorkflowTemplate.FIRST_WORKFLOW_PATH).exists())
        assertTrue(git.commands.single { "commit" in it }.last().endsWith("[skip ci]"))
    }

    @Test
    fun firstGodotPushRunsItsExistingWorkflowAndExcludesLocalReferences() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("firstGodotPush")
        com.orqen.harness.runtime.GameProjectStarter.create(root, "Game", true, "dev.orqen.game")
        val workflow = File(root, ".github/workflows/godot-android.yml")
        val original = workflow.readText()
        val git = FakeGit(listOf("project.godot", ".ai/kit.zip", ".godot/cache", "export_credentials.cfg"))
        val publisher = ProjectPublisher(root, "/workspace/new", git)
        publisher.prepareRepository("https://github.com/owner/game.git", "main")
        assertTrue(publisher.publish("Initial Godot project", "main", initialPushOnly = true).second)
        assertEquals("Initial Godot project", git.commands.single { "commit" in it }.last())
        val unstaged = git.commands.filter { "reset" in it }.map { it.last() }.toSet()
        assertEquals(setOf(".ai/kit.zip", ".godot/cache", "export_credentials.cfg"), unstaged)
        assertEquals(original, workflow.readText())
    }

    @Test
    fun trackedPrivateGodotReferencesBlockPushWithoutRewritingHistory() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("trackedGodotReferences")
        com.orqen.harness.runtime.GameProjectStarter.create(root, "Game", true, "dev.orqen.game")
        val git = FakeGit(listOf("project.godot")).apply { trackedPrivate = ".ai/kit.zip\u0000" }
        val publisher = ProjectPublisher(root, "/workspace/game", git)
        assertTrue(runCatching { publisher.publish("Build", "main") }.isFailure)
        assertEquals(0, git.commits)
        assertEquals(0, git.pushes)
    }

    @Test
    fun excludesGeneratedApksBuildOutputsAndCredentialsFromTheCommit() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("workspace")
        val git = FakeGit(
            listOf(
                "app/src/main/Main.kt",
                "build/intermediates/classes.jar",
                "app/build/outputs/apk/debug/app-debug.apk",
                ".orqen/artifacts/apk/app-debug.apk",
                "release.jks",
                "original.p12",
                "release.pk8",
                "local.properties",
                ".env",
                "app/src/main/Other.kt",
            ),
        )
        val publisher = ProjectPublisher(root, "/workspace/demo", git)
        publisher.prepareRepository("https://github.com/owner/demo.git", "main", "workflow")
        publisher.publish("feat: build", "main")

        val resets = git.commands.filter { "reset" in it }.map { it.last() }
        assertTrue("app/build/outputs/apk/debug/app-debug.apk" in resets)
        assertTrue(".orqen/artifacts/apk/app-debug.apk" in resets)
        assertTrue("release.jks" in resets)
        assertTrue("original.p12" in resets)
        assertTrue("release.pk8" in resets)
        assertTrue("local.properties" in resets)
        assertTrue(".env" in resets)
        assertFalse("app/src/main/Main.kt" in resets)
        assertEquals(1, git.commits)
    }

    @Test
    fun makesNoCommitWhenNothingChangedButStillPushes() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("workspace")
        val git = FakeGit(emptyList())
        val publisher = ProjectPublisher(root, "/workspace/demo", git)
        publisher.prepareRepository("https://github.com/owner/demo.git", "main", "workflow")

        val (_, changed) = publisher.publish("no-op", "main")

        assertFalse(changed)
        assertEquals(0, git.commits)
        assertEquals(1, git.pushes)
    }

    @Test
    fun refusesToRetargetAnExistingDifferentOrigin() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("workspace")
        val git = FakeGit(emptyList())
        git.remote = "https://github.com/someone/else.git"
        val publisher = ProjectPublisher(root, "/workspace/demo", git)

        val error = runCatching {
            kotlinx.coroutines.runBlocking {
                publisher.prepareRepository("https://github.com/owner/demo.git", "main", "workflow")
            }
        }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
    }

    @Test
    fun acceptsAnExistingMatchingOrigin() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("workspace")
        val git = FakeGit(listOf("Main.kt"))
        git.remote = "https://github.com/owner/demo.git"
        val publisher = ProjectPublisher(root, "/workspace/demo", git)

        publisher.prepareRepository("https://github.com/owner/demo.git", "main", "workflow")

        assertTrue(git.commands.none { "add" in it && "remote" in it })
        assertEquals("https://github.com/owner/demo.git", publisher.remoteUrl())
    }

    @Test
    fun reportsWorkingTreeStateOnlyForGitRepositories() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("workspace")
        val git = FakeGit(emptyList())
        val publisher = ProjectPublisher(root, "/workspace/demo", git)
        assertFalse(publisher.hasUncommittedChanges())

        File(root, ".git").mkdirs()
        assertFalse(publisher.hasUncommittedChanges())
        assertEquals("1".repeat(40), publisher.currentHead())
    }

    @Test
    fun firstAndroidBuildCreatesOneWorkflowAndExistingNameSurvivesNextBuild() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("firstAndroid")
        val publisher = ProjectPublisher(root, "/workspace/demo", FakeGit(emptyList()))
        val plan = AndroidBuildPlan("mobile", "debug", ":mobile:assembleDebug",
            ":mobile:testDebugUnitTest", "mobile/build/outputs/apk/debug")
        val workflow = AndroidWorkflowTemplate.render(plan)
        publisher.prepareRepository("https://github.com/owner/demo.git", "main", workflow)
        val first = File(root, ".github/workflows/gradle-build.yml")
        assertEquals(workflow, first.readText())
        assertTrue(first.readText().contains(":mobile:testDebugUnitTest"))
        assertTrue(first.readText().contains(AndroidWorkflowTemplate.SIGNING_MARKER))
        assertEquals(AndroidWorkflowTemplate.FIRST_WORKFLOW_PATH, WorkflowTriggerInspector.inspect(root).workflowPath)
        val renamed = first.resolveSibling("my-android-ci.yml")
        assertTrue(first.renameTo(renamed))
        publisher.prepareRepository("https://github.com/owner/demo.git", "main", workflow)
        assertEquals(listOf(renamed.name), renamed.parentFile.list().orEmpty().toList())
        assertEquals(".github/workflows/my-android-ci.yml", WorkflowTriggerInspector.inspect(root).workflowPath)
    }

    @Test
    fun refusesFirstWorkflowWriteThroughSymlink() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("firstSymlink")
        val outside = temporary.newFolder("outside")
        java.nio.file.Files.createSymbolicLink(File(root, ".github").toPath(), outside.toPath())
        val publisher = ProjectPublisher(root, "/workspace/demo", FakeGit(emptyList()))
        val failure = runCatching {
            publisher.prepareRepository("https://github.com/owner/demo.git", "main", "workflow")
        }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertTrue(outside.list().orEmpty().isEmpty())
    }

    @Test
    fun keepsAnExistingWorkflowItDidNotGenerateWhenItCanStartABuild() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("workspace")
        val workflow = File(root, AndroidWorkflowTemplate.WORKFLOW_PATH)
        workflow.parentFile?.mkdirs()
        val existing = """
            name: Android Build
            on:
              push:
                branches: [ main ]
        """.trimIndent()
        workflow.writeText(existing)

        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val publisher = ProjectPublisher(root, "/workspace/demo", git)
        publisher.prepareRepository("https://github.com/owner/demo.git", "main", "name: Generated by Orqen")

        assertEquals("The repository's own workflow must be preserved", existing, workflow.readText())
    }

    @Test
    fun upgradesGeneratedLegacyGradleWorkflowInPlaceButKeepsCustomPipeline() = kotlinx.coroutines.runBlocking {
        val legacy = """
            name: gradle-build
            # Generated by ORQEN. Edit the Gradle task below if the module or flavour changes.
            on:
              push:
                branches: [ main ]
                paths-ignore:
                  - "docs/**"
            jobs:
              build:
                steps:
                  - name: Install the pinned debug signing key
                    run: ./gradlew :app:assembleDebug
                  - uses: actions/upload-artifact@v4
        """.trimIndent()
        val replacement = AndroidWorkflowTemplate.render(AndroidBuildPlan(
            "app", "debug", ":app:assembleDebug", ":app:testDebugUnitTest", "app/build/outputs/apk/debug",
        ))
        val root = temporary.newFolder("managed")
        val path = File(root, ".github/workflows/gradle-build.yml").apply {
            parentFile.mkdirs()
            writeText(legacy)
        }
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val publisher = ProjectPublisher(root, "/workspace/demo", git)
        publisher.prepareRepository("https://github.com/owner/demo.git", "main", replacement)
        val upgraded = path.readText()
        assertTrue(AndroidWorkflowTemplate.SIGNING_MARKER in upgraded)
        assertTrue("docs/**" in upgraded)
        val trigger = WorkflowTriggerInspector.inspect(root)
        assertTrue(trigger.hasPushTrigger)
        assertFalse("Preserve the original push-only workflow", trigger.hasManualDispatch)
        assertEquals(".github/workflows/gradle-build.yml", trigger.workflowPath)
        assertFalse(File(root, AndroidWorkflowTemplate.WORKFLOW_PATH).exists())

        val customRoot = temporary.newFolder("custom")
        val custom = legacy.replace("# Generated by ORQEN", "# Repository-owned CI")
        val customPath = File(customRoot, ".github/workflows/gradle-build.yml").apply {
            parentFile.mkdirs()
            writeText(custom)
        }
        ProjectPublisher(customRoot, "/workspace/demo", git)
            .prepareRepository("https://github.com/owner/demo.git", "main", replacement)
        assertEquals(custom, customPath.readText())
        assertFalse(File(customRoot, AndroidWorkflowTemplate.WORKFLOW_PATH).exists())
    }

    @Test
    fun refusesAnExistingWorkflowThatCanNeverStart() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("workspace")
        val workflow = File(root, AndroidWorkflowTemplate.WORKFLOW_PATH)
        workflow.parentFile?.mkdirs()
        workflow.writeText(
            """
            name: Release
            on:
              pull_request:
            """.trimIndent(),
        )

        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val publisher = ProjectPublisher(root, "/workspace/demo", git)
        val error = runCatching {
            publisher.prepareRepository("https://github.com/owner/demo.git", "main", "name: Generated by Orqen")
        }.exceptionOrNull()

        assertTrue("Expected a refusal", error is IllegalStateException)
        assertTrue(
            "The message must explain the missing trigger",
            error?.message.orEmpty().contains("workflow_dispatch"),
        )
    }

    @Test
    fun publishesLatestLocalWorkWithoutPullingOrRebasing() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("local-source")
        val git = FakeGit(listOf("notes/new-upload.md"))
        val publisher = ProjectPublisher(root, "/workspace/demo", git)
        publisher.prepareRepository("https://github.com/owner/demo.git", "main")
        val (sha, changed) = publisher.publish("Build the project", "main")
        assertTrue(changed)
        assertEquals(git.head, sha)
        assertEquals(1, git.commits)
        assertEquals(1, git.pushes)
        assertFalse(git.commands.any { args -> args.any { it in setOf("fetch", "pull", "rebase", "merge") } })
    }

    @Test
    fun remoteAdvancementRejectsPushWithoutChangingLocalFilesOrForcing() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("remote-ahead")
        val local = File(root, "local-only.md").apply { writeText("new version on this device") }
        val git = FakeGit(listOf(local.name)).apply { pushFailure = "! [rejected] HEAD -> main (fetch first)" }
        val publisher = ProjectPublisher(root, "/workspace/demo", git)
        publisher.prepareRepository("https://github.com/owner/demo.git", "main")

        val error = runCatching { publisher.publish("Build the project", "main") }.exceptionOrNull()

        assertTrue(error?.message.orEmpty().contains("local work is saved"))
        assertEquals("new version on this device", local.readText())
        assertEquals(1, git.commits)
        assertEquals(0, git.pushes)
        assertFalse(git.commands.any { args -> args.any { it in setOf("fetch", "pull", "rebase", "merge", "--force") } })
    }

    @Test
    fun explainsThatAWorkflowFileNeedsTheWorkflowPermission() = kotlinx.coroutines.runBlocking {
        val root = temporary.newFolder("workspace")
        val git = FakeGit(listOf("app/src/main/Main.kt")).apply {
            pushFailure = "remote: refusing to allow a Personal Access Token to create or update workflow"
        }
        val publisher = ProjectPublisher(root, "/workspace/demo", git)

        publisher.prepareRepository("https://github.com/owner/demo.git", "main", "name: Generated by Orqen")
        val error = runCatching { publisher.publish("Build the project", "main") }.exceptionOrNull()

        val message = error?.message.orEmpty()
        assertTrue("Expected an actionable message, got: $message", message.contains("Workflows"))
    }
}
