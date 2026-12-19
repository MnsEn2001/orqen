package com.orqen.harness.runtime

import com.orqen.harness.network.ManagedProviderFailure
import com.orqen.harness.ui.ProjectTurn
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WebsiteFirstWorkTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun directPoliteWebsiteRequestsExecuteAndAdviceRemainsReadOnly() {
        listOf("ช่วยสร้างเว็บไซต์ให้หน่อยได้ไหม", "อยากให้คุณทำเว็บร้านกาแฟให้หน่อยครับ",
            "Please create a website for my café?").forEach {
            assertEquals(it, ProjectTurn.EXECUTE, ProjectTurn.classify(it))
        }
        listOf("ถ้าสร้างเว็บต้องทำยังไง", "ช่วยวางแผนสร้างเว็บไซต์", "How do I create a website?")
            .forEach { assertEquals(it, ProjectTurn.DISCUSS, ProjectTurn.classify(it)) }
    }

    @Test fun managedToolsCreateWebFromEmptyFolderAndReadBackTheEntryPoint() {
        val workspace = folder.newFolder("web")
        val tools = ManagedProjectTools(workspace.toPath())
        val files = linkedMapOf("index.html" to "<link rel='stylesheet' href='style.css'><button>Test</button><script src='app.js'></script>",
            "style.css" to "button { color: #246; }", "app.js" to "document.querySelector('button').onclick = () => {};")
        for ((name, content) in files) {
            val action = tools.prepare("write_file", JSONObject().put("path", name).put("content", content))
            assertFalse(action.alwaysAsk)
            action.perform()
        }
        assertEquals(files["index.html"], tools.prepare("read_file", JSONObject().put("path", "index.html")).perform())
        assertFalse(workspace.resolve(".github").exists())
        assertTrue(ManagedWebsiteBrief.instructions.contains("root index.html"))
    }

    @Test fun badModelAndProtocolDoNotRetryButRateLimitAndNetworkCanRecover() {
        val policy = AutoResumePolicy(enabled = true)
        for (code in listOf(400, 404, 405, 415, 422)) {
            val reason = ManagedProviderFailure.forStatus(code).message.orEmpty()
            assertTrue(reason.contains("HTTP $code"))
            assertTrue(RunRetryPolicy.decide(0, reason, policy) is ResumeDecision.Stop)
        }
        for (code in listOf(0, 429, 503)) {
            assertTrue(RunRetryPolicy.decide(0, ManagedProviderFailure.forStatus(code).message.orEmpty(), policy) is ResumeDecision.Retry)
        }
    }
}
