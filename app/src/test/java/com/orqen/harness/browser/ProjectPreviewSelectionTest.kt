package com.orqen.harness.browser

import java.net.InetAddress
import java.net.ServerSocket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProjectPreviewSelectionTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun anUnattributedListeningServerIsNotChosenForAnotherProject() {
        val web = folder.newFolder()
        web.resolve("index.html").writeText("<h1>Project A</h1>")
        val empty = folder.newFolder()
        // Deliberately choose a previously auto-discovered default port, not an
        // ephemeral port that the old selection code would never have noticed.
        val listener = listOf(5173, 3000, 8000).firstNotNullOfOrNull { port ->
            runCatching { ServerSocket(port, 5, InetAddress.getByName("127.0.0.1")) }.getOrNull()
        } ?: error("No test preview port available.")
        listener.use { server ->
            check(server.isBound)
            assertEquals("https://orqen.workspace/ws/index.html", DevServerManager.resolveBestPreviewUrl(web))
            assertNull(DevServerManager.resolveBestPreviewUrl(empty))
        }
    }

    @Test fun scopedTerminalLinkAndExplicitGameEntryStillResolve() {
        val web = folder.newFolder()
        web.resolve("index.html").writeText("<h1>Static fallback</h1>")
        val terminal = "http://127.0.0.1:4173/"
        assertEquals(terminal, DevServerManager.resolveBestPreviewUrl(web, terminal))
        assertNull(DevServerManager.resolveBestPreviewUrl(null, terminal))
        val game = folder.newFolder()
        game.resolve("play.html").writeText("<h1>Game</h1>")
        val gameUrl = "https://orqen.workspace/ws/play.html"
        assertEquals(gameUrl, DevServerManager.resolveBestPreviewUrl(game, gameUrl))
    }

    @Test fun invalidInitialUrlFallsBackToTheCurrentProjectHtml() {
        val project = folder.newFolder()
        project.resolve("dist").mkdir()
        project.resolve("dist/index.html").writeText("<h1>Local preview</h1>")
        assertEquals("https://orqen.workspace/ws/dist/index.html",
            DevServerManager.resolveBestPreviewUrl(project, "not a preview URL"))
    }
}
