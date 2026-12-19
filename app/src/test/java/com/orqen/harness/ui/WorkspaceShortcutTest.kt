package com.orqen.harness.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkspaceShortcutTest {
    @Test fun assistantChatAndCallUseSeparateExistingRoutes() {
        val calls = mutableListOf<Boolean>()
        WorkspaceShortcut.GLOBAL_CHAT.open({ calls.add(it) }, { error("browser") }, { error("terminal") })
        WorkspaceShortcut.GLOBAL_CALL.open({ calls.add(it) }, { error("browser") }, { error("terminal") })
        assertEquals(listOf(false, true), calls)
    }

    @Test fun browserAndTerminalOnlyOpenTheirOwnGlobalSurface() {
        val routes = mutableListOf<String>()
        val assistant = fun(ignored: Boolean): Unit { error("assistant") }
        WorkspaceShortcut.BROWSER.open(assistant, { routes.add("browser") }, { error("terminal") })
        WorkspaceShortcut.TERMINAL.open(assistant, { error("browser") }, { routes.add("terminal") })
        assertEquals(listOf("browser", "terminal"), routes)
    }
}
