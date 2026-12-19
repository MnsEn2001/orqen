package com.orqen.harness.runtime

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class GameApkProjectStarterTest {
    @Test fun createsStandaloneAndroidTargetFromSingleWebSource() = withWorkspace { root ->
        GameApkProjectStarter.create(root, "เกม N's <&>", "dev.orqen.fixture.game")
        assertTrue(root.resolve("settings.gradle.kts").readText().contains("include(\":app\")"))
        val build = root.resolve("app/build.gradle.kts").readText()
        assertTrue(build.contains("applicationId = \"dev.orqen.fixture.game\""))
        assertTrue(build.contains("assets.setSrcDirs(listOf(rootProject.file(\"game\")))"))
        assertTrue(root.resolve("game/index.html").readText().contains("เกม N&#39;s &lt;&amp;&gt;"))
        assertTrue(root.resolve("game/game.js").isFile)
        assertTrue(root.resolve("game/orqen-game.json").isFile)
        assertFalse(root.resolve("app/src/main/assets").exists())
        assertTrue(root.resolve("app/src/main/AndroidManifest.xml").readText().contains("android:label=\"@string/app_name\""))
        assertFalse(root.resolve("app/src/main/AndroidManifest.xml").readText().contains("android.permission.INTERNET"))
    }

    @Test fun leavesNonemptyWorkspaceIntact() = withWorkspace { root ->
        root.resolve("mine.txt").writeText("keep this")
        assertThrows(IllegalArgumentException::class.java) {
            GameApkProjectStarter.create(root, "Game", "dev.orqen.fixture")
        }
        assertEquals(listOf("mine.txt"), root.list()!!.toList())
        assertEquals("keep this", root.resolve("mine.txt").readText())
    }

    @Test fun validatesPackageBeforeCreatingDirectories() = withWorkspace { root ->
        for (id in listOf("", "game", "x..y", "x.7y", "x.y/../z", "x.y\n", "x.y\"\$inject")) {
            val missing = root.resolve("missing")
            assertThrows(id, IllegalArgumentException::class.java) {
                GameApkProjectStarter.create(missing, "Game", id)
            }
            assertFalse(missing.exists())
        }
    }

    @Test fun rejectsWorkspaceSymlinkWithoutWritingThroughIt() = withWorkspace { root ->
        val victim = root.resolve("victim").apply { mkdir() }
        val link = root.resolve("link")
        Files.createSymbolicLink(link.toPath(), victim.toPath())
        assertThrows(IllegalArgumentException::class.java) {
            GameApkProjectStarter.create(link, "Game", "dev.orqen.fixture")
        }
        assertTrue(victim.list()!!.isEmpty())
    }

    private fun withWorkspace(test: (File) -> Unit) {
        val root = Files.createTempDirectory("orqen-apk-starter-test").toFile()
        try {
            test(root)
        } finally {
            root.deleteRecursively()
        }
    }
}
