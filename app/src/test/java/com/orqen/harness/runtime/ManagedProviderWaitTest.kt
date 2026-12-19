package com.orqen.harness.runtime

import com.orqen.harness.model.*
import com.orqen.harness.network.ManagedProviderDeadline
import com.orqen.harness.network.ManagedProviderFailure
import com.orqen.harness.ui.ChatTranscriptExport
import java.io.Closeable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedProviderWaitTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun activelyWaitingForUserAndNativeBuildAreNotPutOnManagedToolClock() {
        assertNull(ManagedToolWait.limitMillis("write_file", true))
        assertNull(ManagedToolWait.limitMillis("Bash", false))
        assertEquals(30_000L, ManagedToolWait.limitMillis("write_file", false))
        assertEquals(25_000L, ManagedToolWait.limitMillis("check_syntax", false))
        assertEquals(210_000L, ManagedToolWait.limitMillis("install_runtime_tool", false))
    }

    @Test fun deadlineClosesSocketEvenIfWorkerHasNotReturned() = runBlocking {
        val open = CountDownLatch(1)
        val abort = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            val result = withTimeoutOrNull(450L) {
                ManagedProviderDeadline.await { register ->
                    register(Closeable { abort.countDown() })
                    open.countDown()
                    while (release.count > 0) {
                        try { release.await(50, TimeUnit.MILLISECONDS) } catch (_: InterruptedException) { }
                    }
                    "late reply"
                }
            }
            assertNull(result)
            assertEquals(0L, open.count)
            assertTrue(abort.await(2, TimeUnit.SECONDS))
        } finally { release.countDown() }
    }

    private fun proposal(id: String, tool: String, vararg args: Pair<String, String>) =
        JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
            JSONObject().put("tool_calls", JSONArray().put(JSONObject().put("id", id).put("function",
                JSONObject().put("name", tool).put("arguments", JSONObject(args.toMap()).toString())))))))
    private val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")

    @Test fun persistentTimeoutStopsAfterBoundedRetriesWithoutReplayingWrites() = runBlocking {
        val workspace = folder.newFolder()
        val work = workspace.resolve("example.txt")
        var attempts = 0
        val waits = mutableListOf<Long>()
        val session = ManagedDshSession({ _, _, _, messages, _, _ ->
            if (attempts++ == 0) proposal("write-once", "write_file", "path" to "example.txt", "content" to "kept")
            else {
                assertEquals("kept", work.readText())
                assertEquals(4, messages.length())
                assertEquals("write-once", messages.getJSONObject(3).getString("tool_call_id"))
                throw ManagedProviderFailure.forStatus(0)
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, backoff = { waits += it })
        val events = mutableListOf<RuntimeEvent>()
        val error = runCatching {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Write", { false }, { _, _ -> "" }) { events += it }
        }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().startsWith("ORQEN_MANAGED_WAIT_EXHAUSTED"))
        assertEquals(RunFailureKind.CONFIGURATION, RunFailureClassifier.classify(error!!.message!!))
        assertEquals(6, attempts)
        assertEquals(listOf(2000L, 5000L, 12000L, 25000L), waits)
        assertEquals(1, events.filterIsInstance<RuntimeEvent.ToolStarted>().size)
        assertEquals("kept", work.readText())
    }

    @Test fun manyProductiveStepsCanRecoverFromProviderTimeoutsWithoutStartingOver() = runBlocking {
        val workspace = folder.newFolder()
        var step = 0
        var retry = false
        val session = ManagedDshSession({ _, route, _, _, _, _ ->
            if (step == 18) {
                JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content", "Saved all 18 files."))))
            } else if (!retry) {
                assertEquals(100_000L, route.responseDeadlineMillis)
                retry = true
                throw ManagedProviderFailure.forStatus(0)
            } else {
                assertEquals(145_000L, route.responseDeadlineMillis)
                retry = false
                val index = step++
                proposal("save-$index", "write_file", "path" to "step-$index.txt", "content" to "kept")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, backoff = {})
        session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Write 18 files", { false }, { _, _ -> "" }) {}
        assertEquals(18, workspace.listFiles().orEmpty().size)
    }

    @Test fun separateOutagesRecoverInTheSameRunAndKeepToolResults() = runBlocking {
        val workspace = folder.newFolder()
        val waits = mutableListOf<Long>()
        val events = mutableListOf<RuntimeEvent>()
        var calls = 0
        var snapshot = ""
        val session = ManagedDshSession({ _, _, _, messages, _, _ ->
            when (calls++) {
                0 -> {
                    snapshot = messages.toString()
                    throw ManagedProviderFailure.forStatus(0)
                }
                1 -> {
                    assertEquals(snapshot, messages.toString())
                    proposal("save", "write_file", "path" to "first.kt", "content" to "val first = 1")
                }
                2 -> {
                    assertEquals("save", messages.getJSONObject(3).getString("tool_call_id"))
                    snapshot = messages.toString()
                    throw ManagedProviderFailure.forStatus(503, 10_000L)
                }
                3 -> {
                    assertEquals(snapshot, messages.toString())
                    throw ManagedProviderFailure.forStatus(429, 7_000L)
                }
                4 -> {
                    assertEquals(snapshot, messages.toString())
                    assertEquals("val first = 1", workspace.resolve("first.kt").readText())
                    proposal("next", "write_file", "path" to "second.kt", "content" to "val second = 2")
                }
                else -> JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                    JSONObject().put("content", "Saved both files."))))
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, backoff = { waits += it })
        session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Write", { false }, { _, _ -> "" }) { events += it }
        assertEquals(listOf(2000L, 10000L, 7000L), waits)
        assertEquals(6, calls)
        assertEquals(2, events.filterIsInstance<RuntimeEvent.ToolStarted>().size)
        assertEquals("val second = 2", workspace.resolve("second.kt").readText())
        assertTrue(events.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun truncatedReplyRecoveryKeepsCompletedWritesThroughNetworkRetry() = runBlocking {
        val workspace = folder.newFolder()
        val events = mutableListOf<RuntimeEvent>()
        val waits = mutableListOf<Long>()
        var exchange = 0
        var immutableSystem = ""
        var retryRequest = ""
        val session = ManagedDshSession({ _, _, _, messages, _, run ->
            assertEquals("session", run)
            val system = messages.getJSONObject(0).getString("content")
            if (exchange == 0) immutableSystem = system else assertEquals(immutableSystem, system)
            val request = messages.toString()
            assertFalse(request.contains("PARTIAL_MUTATION"))
            when (exchange++) {
                0 -> proposal("first", "write_file", "path" to "saved.kt", "content" to "first")
                1, 2, 3, 6 -> {
                    // Even syntactically complete-looking mutations must be discarded
                    // when the enclosing provider response reports a length cutoff.
                    val raw = proposal("partial", "write_file", "path" to "partial.kt", "content" to "PARTIAL_MUTATION")
                    raw.getJSONArray("choices").getJSONObject(0).put("finish_reason", "length")
                    com.orqen.harness.network.ManagedToolProtocol.response(ProviderProtocol.OPENAI_CHAT, raw)
                }
                4 -> {
                    retryRequest = request
                    assertTrue(request.contains("smallest useful next action"))
                    throw ManagedProviderFailure.forStatus(0)
                }
                5 -> {
                    assertEquals(retryRequest, request)
                    assertTrue(request.contains("first"))
                    assertEquals("first", workspace.resolve("saved.kt").readText())
                    proposal("next", "write_file", "path" to "resumed.kt", "content" to "second")
                }
                else -> JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                    JSONObject().put("content", "Saved both files."))))
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, backoff = { waits += it })
        session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Write two files", { false }, { _, _ -> "" }) { events += it }
        assertEquals(8, exchange)
        assertEquals(listOf(2000L), waits)
        assertFalse(workspace.resolve("partial.kt").exists())
        assertEquals("first", workspace.resolve("saved.kt").readText())
        assertEquals("second", workspace.resolve("resumed.kt").readText())
        assertEquals(2, events.filterIsInstance<RuntimeEvent.ToolStarted>().size)
        assertTrue(events.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun repeatedCutoffsUseCompactCheckpointAndFinishWithoutManualResume() = runBlocking {
        val workspace = folder.newFolder()
        val large = "A".repeat(18_000)
        var requests = 0
        val events = mutableListOf<RuntimeEvent>()
        val adapter = ManagedDshSession({ _, _, _, messages, _, id ->
            assertEquals("same-task", id)
            assertEquals("Keep saved edits and finish", messages.getJSONObject(1).getString("content"))
            when (requests++) {
                0 -> proposal("saved", "write_file", "path" to "first.txt", "content" to large)
                1 -> proposal("read", "read_file", "path" to "first.txt")
                in 2..5 -> JSONObject().put("_orqen_output_limited", true)
                6 -> {
                    assertFalse(messages.toString().contains(large))
                    assertTrue(messages.toString().contains("Do not repeat completed operations"))
                    assertEquals(large, workspace.resolve("first.txt").readText())
                    proposal("remaining", "write_file", "path" to "remaining.txt", "content" to "done")
                }
                else -> JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                    JSONObject().put("content", "Both files are ready."))))
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        adapter.run("project", "same-task", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Keep saved edits and finish", { false }, { _, _ -> "" }) { events += it }
        assertEquals(8, requests)
        assertEquals("done", workspace.resolve("remaining.txt").readText())
        assertEquals(3, events.filterIsInstance<RuntimeEvent.ToolStarted>().size)
        assertTrue(events.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun contextPreflightRejectsFullHistoryThenRecoversSameTask() = runBlocking {
        val workspace = folder.newFolder()
        val large = "A".repeat(18_000)
        var requests = 0
        val events = mutableListOf<RuntimeEvent>()
        val adapter = ManagedDshSession({ _, _, _, messages, _, id ->
            assertEquals("same-task", id)
            assertEquals("Complete my task", messages.getJSONObject(1).getString("content"))
            when (requests++) {
                0 -> proposal("saved", "write_file", "path" to "saved.txt", "content" to large)
                1 -> {
                    assertTrue(messages.toString().contains(large))
                    throw com.orqen.harness.network.ManagedContextLimit()
                }
                else -> {
                    assertFalse(messages.toString().contains(large))
                    JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                        JSONObject().put("content", "Saved the file."))))
                }
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        adapter.run("project", "same-task", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Complete my task", { false }, { _, _ -> "" }) { events += it }
        assertEquals(3, requests)
        assertEquals(large, workspace.resolve("saved.txt").readText())
        assertEquals(1, events.filterIsInstance<RuntimeEvent.ToolStarted>().size)
        assertTrue(events.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun failedToolsDoNotResetOutputRetryLimitAndUserStopInterruptsRecovery() = runBlocking {
        val workspace = folder.newFolder()
        var exchange = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val step = exchange++
            if (step % 2 == 0) JSONObject().put("_orqen_output_limited", true)
            else proposal("failed-$step", "read_file", "path" to "missing-$step.txt")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val failure = runCatching {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Write", { false }, { _, _ -> "" }) {}
        }.exceptionOrNull()
        assertTrue(failure?.message.orEmpty().startsWith("ORQEN_OUTPUT_LIMIT"))
        assertEquals(11, exchange)

        exchange = 0
        var stopped = false
        val cancelled = runCatching {
            session.run("project", "cancel", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Write", { stopped }, { _, _ -> "" }) {
                if (it is RuntimeEvent.RunStatus && it.phase == RunPhase.RECOVERING) stopped = true
            }
        }.exceptionOrNull()
        assertEquals("Stopped by user", cancelled?.message)
        assertEquals(1, exchange)
    }

    @Test fun outputCutoffRetriesStillHaveATaskWideCapDespiteProductiveWrites() = runBlocking {
        val workspace = folder.newFolder()
        var exchange = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val step = exchange++
            if (step % 2 == 0) JSONObject().put("_orqen_output_limited", true)
            else proposal("save-$step", "write_file", "path" to "page-$step.txt", "content" to "saved")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val failure = runCatching {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Write", { false }, { _, _ -> "" }) {}
        }.exceptionOrNull()
        assertTrue(failure?.message.orEmpty().startsWith("ORQEN_OUTPUT_LIMIT"))
        assertEquals(129, exchange)
        assertEquals(64, workspace.listFiles().orEmpty().size)
    }

    @Test fun losingNetworkAfterAWriteWaitsWithoutSpendingRetriesAndContinuesThatExchange() = runBlocking {
        val workspace = folder.newFolder()
        val disconnected = kotlinx.coroutines.CompletableDeferred<Unit>()
        val connected = kotlinx.coroutines.CompletableDeferred<Unit>()
        var hasRoute = true
        var calls = 0
        val history = mutableListOf<RuntimeEvent>()
        val gate = object : ManagedNetworkGate {
            override fun offline() = !hasRoute
            override suspend fun awaitDefaultNetwork() {
                disconnected.complete(Unit)
                connected.await()
            }
        }
        val session = ManagedDshSession({ _, _, _, messages, _, _ ->
            when (calls++) {
                0 -> proposal("save-before-loss", "write_file", "path" to "saved.txt", "content" to "kept")
                1 -> {
                    hasRoute = false
                    throw ManagedProviderFailure.forStatus(0)
                }
                else -> {
                    assertEquals("save-before-loss", messages.getJSONObject(3).getString("tool_call_id"))
                    assertEquals("kept", workspace.resolve("saved.txt").readText())
                    JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                        JSONObject().put("content", "Resumed successfully."))))
                }
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> },
            backoff = { error("Offline wait must not spend the provider budget") }, networkGate = gate)
        val run = launch {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Write", { false }, { _, _ -> "" }) { history += it }
        }
        kotlinx.coroutines.withTimeout(5_000L) { disconnected.await() }
        assertTrue(session.isWaitingForNetwork("session"))
        assertFalse(session.isWaitingForNetwork("other"))
        assertEquals(2, calls)
        hasRoute = true
        connected.complete(Unit)
        run.join()
        assertFalse(session.isWaitingForNetwork("session"))
        assertEquals(3, calls)
        assertEquals(1, history.filterIsInstance<RuntimeEvent.ToolStarted>().size)
        assertTrue(history.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun cancellingOfflineWaitReleasesRunWithoutIssuingAProviderRequest() = runBlocking {
        val workspace = folder.newFolder()
        val disconnected = kotlinx.coroutines.CompletableDeferred<Unit>()
        val gate = object : ManagedNetworkGate {
            override fun offline() = true
            override suspend fun awaitDefaultNetwork() {
                disconnected.complete(Unit)
                kotlinx.coroutines.awaitCancellation()
            }
        }
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            error("No provider request should run while Android has no default network")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, networkGate = gate)
        val run = launch {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Write", { false }, { _, _ -> "" }) {}
        }
        kotlinx.coroutines.withTimeout(5_000L) { disconnected.await() }
        assertTrue(session.isWaitingForNetwork("session"))
        run.cancel()
        run.join()
        assertFalse(session.isWaitingForNetwork("session"))
    }

    @Test fun permanentAccountAndConfigurationFailuresDoNotRetry() = runBlocking {
        val workspace = folder.newFolder()
        listOf(ManagedProviderFailure.forStatus(401), ManagedProviderFailure.forStatus(404),
            ManagedProviderFailure.forStatus(402),
            ManagedProviderFailure.forStatus(429, 120_000L,
                """{"error":{"code":"insufficient_quota","message":"PRIVATE_BODY"}}""")).forEach { failure ->
            assertFalse(failure.message.orEmpty().contains("PRIVATE_BODY"))
            assertFalse(failure.retryable)
            var attempts = 0
            val session = ManagedDshSession({ _, _, _, _, _, _ ->
                attempts++
                throw failure
            }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, backoff = { error("Must not retry") })
            val result = runCatching {
                session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                    PermissionMode.FULL_AUTO, "fixture", "Write", { false }, { _, _ -> "" }) {}
            }
            assertSame(failure, result.exceptionOrNull())
            assertEquals(1, attempts)
        }
    }

    @Test fun rateLimitWithoutHeaderAndLongRetryAfterWaitInSameExchangeBeyondOldRetryCount() = runBlocking {
        val workspace = folder.newFolder()
        val waits = mutableListOf<Long>()
        val events = mutableListOf<RuntimeEvent>()
        var attempts = 0
        var monotonic = 0L
        var saved = ""
        val session = ManagedDshSession({ _, _, _, history, _, runId ->
            assertEquals("same-run", runId)
            when (attempts++) {
                0 -> proposal("first", "write_file", "path" to "first.txt", "content" to "first")
                1 -> { saved = history.toString(); throw ManagedProviderFailure.forStatus(429) }
                2 -> { assertEquals(saved, history.toString()); throw ManagedProviderFailure.forStatus(429, 120_000L) }
                in 3..16 -> { assertEquals(saved, history.toString()); throw ManagedProviderFailure.forStatus(429) }
                17 -> {
                    assertEquals(saved, history.toString())
                    assertEquals("first", workspace.resolve("first.txt").readText())
                    proposal("second", "write_file", "path" to "second.txt", "content" to "second")
                }
                else -> JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                    JSONObject().put("content", "Both files kept."))))
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> },
            monotonicNanos = { monotonic }, backoff = {
                waits += it
                // Advancing the fake wall clock verifies that cooldown isn't charged as active work.
                monotonic += ManagedWorkloadBudget.ACTIVE_NANOS
            })
        session.run("project", "same-run", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Write two files", { false }, { _, _ -> "" }) { events += it }
        assertEquals(listOf(5_000L, 120_000L, 25_000L, 60_000L), waits.take(4))
        assertEquals(16, waits.size)
        assertEquals(19, attempts)
        assertEquals(2, events.filterIsInstance<RuntimeEvent.ToolStarted>().size)
        assertEquals("second", workspace.resolve("second.txt").readText())
    }

    @Test fun stoppingDuringRateLimitCooldownDoesNotRetry() = runBlocking {
        val workspace = folder.newFolder()
        var stopped = false
        var attempts = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            attempts++
            throw ManagedProviderFailure.forStatus(429, 700_000L)
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, backoff = {
            assertEquals(700_000L, it)
            stopped = true
        })
        val failure = runCatching {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Write", { stopped }, { _, _ -> "" }) {}
        }.exceptionOrNull()
        assertEquals("Stopped by user", failure?.message)
        assertEquals(1, attempts)
        assertFalse(session.isWaitingToReconnect("session"))
    }

    @Test fun stoppingDuringBackoffPreventsAnotherProviderRequest() = runBlocking {
        val workspace = folder.newFolder()
        var stopped = false
        var attempts = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            attempts++
            throw ManagedProviderFailure.forStatus(0)
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, backoff = { stopped = true })
        val result = runCatching {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Write", { stopped }, { _, _ -> "" }) {}
        }
        assertEquals("Stopped by user", result.exceptionOrNull()?.message)
        assertEquals(1, attempts)
    }

    @Test fun productiveWebsiteEditsFinishPastOldExchangeAndBatchLimits() = runBlocking {
        val workspace = folder.newFolder()
        val file = workspace.resolve("app.js")
        file.writeText("const counter = 'step-0:'; // website source")
        var turn = 0
        fun edit(step: Int) = proposal("edit-$step", "edit_file",
            "path" to "app.js", "old_text" to "step-$step:", "new_text" to "step-${step + 1}:")
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val step = turn++
            when {
                step < 14 -> edit(step)
                step == 14 -> {
                    val batch = JSONArray()
                    for (i in 14..25) {
                        batch.put(edit(i).getJSONArray("choices").getJSONObject(0)
                            .getJSONObject("message").getJSONArray("tool_calls").getJSONObject(0))
                    }
                    JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                        JSONObject().put("tool_calls", batch))))
                }
                else -> JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                    JSONObject().put("content", "Saved the website changes."))))
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val events = mutableListOf<RuntimeEvent>()
        session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Update the website", { false }, { _, _ -> "" }) { events += it }
        assertEquals("const counter = 'step-26:'; // website source", file.readText())
        assertEquals(26, events.filterIsInstance<RuntimeEvent.ToolCompleted>().size)
        assertTrue(events.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun productiveRunPassesFormerLifetimeLimitsAndKeepsEveryAcceptedEdit() = runBlocking {
        val workspace = folder.newFolder()
        val file = workspace.resolve("example.js").apply { writeText("const marker = 'step-0:';") }
        val events = mutableListOf<RuntimeEvent>()
        var turns = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val step = turns++
            if (step < 90) proposal("edit-$step", "edit_file", "path" to "example.js",
                "old_text" to "step-$step:", "new_text" to "step-${step + 1}:")
            else JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                JSONObject().put("content", "All 90 bounded edits are saved."))))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Run the requested edits", { false }, { _, _ -> "" }) { events += it }
        assertEquals("const marker = 'step-90:';", file.readText())
        assertEquals(91, turns)
        assertEquals(90, events.filterIsInstance<RuntimeEvent.ToolStarted>().size)
        assertTrue(events.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun manyFailedToolCallsWithoutProgressStillStopBeforeAnotherBatch() = runBlocking {
        val workspace = folder.newFolder()
        var turns = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val batch = turns++
            val calls = JSONArray()
            repeat(12) { item ->
                calls.put(JSONObject().put("id", "$batch-$item").put("function",
                    JSONObject().put("name", "unknown_tool").put("arguments", "{}")))
            }
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                JSONObject().put("tool_calls", calls))))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val result = runCatching {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Write", { false }, { _, _ -> "" }) {}
        }
        assertEquals("ORQEN_MANAGED_BUDGET: no_progress", result.exceptionOrNull()?.message)
        assertEquals(7, turns)
        assertEquals(0, workspace.listFiles().orEmpty().size)
    }

    @Test fun elapsedLimitStopsBeforeNextMutationDespitePriorProgress() = runBlocking {
        val workspace = folder.newFolder()
        var time = 0L
        var exchanges = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val turn = exchanges++
            if (turn == 1) time = ManagedWorkloadBudget.ACTIVE_NANOS
            proposal("write-$turn", "write_file", "path" to "edit-$turn.txt", "content" to "saved")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, monotonicNanos = { time })
        val failure = runCatching {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Write", { false }, { _, _ -> "" }) {}
        }.exceptionOrNull()
        assertEquals("ORQEN_MANAGED_BUDGET: runtime", failure?.message)
        assertEquals("saved", workspace.resolve("edit-0.txt").readText())
        assertFalse(workspace.resolve("edit-1.txt").exists())
    }

    @Test fun crossesFormerTokenCeilingAndCompletesOneRunWithoutRepeatingEdits() = runBlocking {
        val workspace = folder.newFolder()
        val events = mutableListOf<RuntimeEvent>()
        var exchanges = 0
        val session = ManagedDshSession({ _, _, _, history, _, runId ->
            assertEquals("same-run", runId)
            val turn = exchanges++
            if (turn > 0) assertEquals("kept", workspace.resolve("edit-${turn - 1}.txt").readText())
            if (turn in 1..3) assertTrue(history.toString().contains("write-${turn - 1}"))
            (if (turn < 3) proposal("write-$turn", "write_file", "path" to "edit-$turn.txt", "content" to "kept")
            else JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                JSONObject().put("content", "All three changes are saved.")))))
                .put(ManagedWorkloadBudget.REPLY_USAGE, 9_000_000L)
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run("project", "same-run", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Write three files", { false }, { _, _ -> "" }) { events += it }
        assertEquals(4, exchanges)
        assertEquals(3, events.filterIsInstance<RuntimeEvent.ToolStarted>().size)
        assertTrue(events.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun offlineWaitingDoesNotCountAsActiveWork() {
        var time = 0L
        val workload = ManagedWorkloadBudget { time }
        val disconnectedAt = ManagedWorkloadBudget.ACTIVE_NANOS / 2
        time = disconnectedAt + ManagedWorkloadBudget.ACTIVE_NANOS
        workload.excludeSuspendedWait(disconnectedAt)
        workload.checkTime()
        time += ManagedWorkloadBudget.ACTIVE_NANOS / 2
        assertEquals("ORQEN_MANAGED_BUDGET: runtime", runCatching { workload.checkTime() }.exceptionOrNull()?.message)
    }

    @Test fun planAndEditRunTogetherWithoutAnExtraApprovalOrExchange() = runBlocking {
        val workspace = folder.newFolder()
        val eventHistory = mutableListOf<RuntimeEvent>()
        var exchanges = 0
        val session = ManagedDshSession({ _, _, _, _, tools, _ ->
            assertEquals("work_plan", tools.getJSONObject(0).getJSONObject("function").optString("name"))
            val message = if (exchanges++ == 0) {
                val write = proposal("create", "write_file", "path" to "index.html", "content" to "<h1>Shop</h1>")
                    .getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                val calls = write.getJSONArray("tool_calls")
                val plan = JSONObject().put("id", "plan").put("function", JSONObject()
                    .put("name", "work_plan").put("arguments", JSONObject()
                    .put("steps", JSONArray(listOf("Create the page", "Check the saved file"))).toString()))
                write.put("tool_calls", JSONArray().put(plan).put(calls.getJSONObject(0)))
            } else JSONObject().put("content", "I created index.html.")
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Create the site", { false }, { _, _ -> "" }) { eventHistory += it }
        assertEquals(2, exchanges)
        assertEquals("<h1>Shop</h1>", workspace.resolve("index.html").readText())
        assertTrue(eventHistory.none { it is RuntimeEvent.ToolRequested })
        val planIndex = eventHistory.indexOfFirst { it is RuntimeEvent.RuntimeLog && it.title == ManagedWorkPlan.EVENT_TITLE }
        val writeIndex = eventHistory.indexOfFirst { it is RuntimeEvent.ToolStarted && it.toolName == "write_file" }
        assertTrue(planIndex in 0 until writeIndex)
        assertTrue(eventHistory.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun repeatedNoOpEditsPauseWithoutTimestampChurn() = runBlocking {
        val workspace = folder.newFolder()
        val file = workspace.resolve("app.js")
        file.writeText("const marker = 'unchanged'; // website source")
        val oldTime = java.nio.file.attribute.FileTime.fromMillis(123_000L)
        java.nio.file.Files.setLastModifiedTime(file.toPath(), oldTime)
        var attempts = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            proposal("noop-${attempts++}", "edit_file", "path" to "app.js",
                "old_text" to "unchanged", "new_text" to "unchanged")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val error = runCatching {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Update the website", { false }, { _, _ -> "" }) {}
        }.exceptionOrNull()
        assertEquals("ORQEN_MANAGED_BUDGET: no_progress", error?.message)
        assertEquals(8, attempts)
        assertEquals(oldTime, java.nio.file.Files.getLastModifiedTime(file.toPath()))
    }

    @Test fun godotDiscoveryCanReadThirteenFilesThenCreateProject() = runBlocking {
        val workspace = folder.newFolder()
        val kit = workspace.resolve("Kyzer_Pixel_Game_Project_Kit _1_-extracted").apply { mkdir() }
        val inputs = listOf("README.md", "AI_MASTER_INSTRUCTIONS.md", "01_Game_Design_Document.md",
            "classes.json", "Player.gd", "MonsterBase.gd", "GameState.gd", "PoolManager.gd",
            "WorldChunkManager.gd", "monsters.json", "skills.json", "items.json", "SpriteSheetSlicer.gd")
        inputs.forEach { kit.resolve(it).writeText("fixture for $it") }
        var turn = 0
        val events = mutableListOf<RuntimeEvent>()
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val i = turn++
            when (i) {
                0 -> proposal("inspect", "inspect_project", "path" to ".")
                in 1..inputs.size -> proposal("read-$i", "read_file", "path" to "${kit.name}/${inputs[i-1]}")
                inputs.size + 1 -> proposal("write", "write_file", "path" to "project.godot",
                    "content" to "config_version=5\n[application]\nconfig/name=\"Fixture\"\n")
                else -> JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                    JSONObject().put("content", "Saved project.godot; runtime not tested."))))
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Create the Godot project", { false }, { _, _ -> "" }) { events += it }
        assertTrue(workspace.resolve("project.godot").readText().contains("config_version=5"))
        assertEquals(15, events.filterIsInstance<RuntimeEvent.ToolCompleted>().size)
        assertTrue(events.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun newLineRangesAreNotRepeatedReads() = runBlocking {
        val workspace = folder.newFolder()
        workspace.resolve("design.md").writeText((1..24).joinToString("\n") { "section $it" })
        var turn = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val i = turn++
            if (i < 12) {
                val result = proposal("excerpt-$i", "read_file", "path" to "design.md")
                result.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                    .getJSONArray("tool_calls").getJSONObject(0).getJSONObject("function").put(
                        "arguments", JSONObject().put("path", "design.md").put("start_line", i * 2 + 1)
                            .put("end_line", i * 2 + 2).toString())
                result
            } else JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                JSONObject().put("content", "Read 24 lines."))))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Read this design document", { false }, { _, _ -> "" }) {}
        assertEquals(13, turn)
    }

    @Test fun uniqueFailingReadsDoNotCountAsProgress() = runBlocking {
        val workspace = folder.newFolder()
        var turns = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val i = turns++
            proposal("missing-$i", "read_file", "path" to "missing-$i.md")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val error = runCatching {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Read", { false }, { _, _ -> "" }) {}
        }.exceptionOrNull()
        assertEquals("ORQEN_MANAGED_BUDGET: no_progress", error?.message)
        assertEquals(8, turns)
    }

    @Test fun rememberExactProjectEditsDoesNotRememberDeletionOrAnotherProject() = runBlocking {
        val workspace = folder.newFolder()
        workspace.resolve("Player.gd").writeText("extends Node2D\nvar speed = 120\nfunc _ready():\n    pass\n")
        val approvals = mutableListOf<RememberedApproval>()
        val requests = mutableListOf<ToolRequest>()
        var turns = 0
        lateinit var session: ManagedDshSession
        session = ManagedDshSession({ _, _, _, _, _, _ ->
            when (turns++) {
                0 -> proposal("edit1", "edit_file", "path" to "Player.gd", "old_text" to "120", "new_text" to "180", "reason" to "Change speed")
                1 -> proposal("edit2", "edit_file", "path" to "Player.gd", "old_text" to "180", "new_text" to "240", "reason" to "Change speed again")
                2 -> proposal("delete", "delete_file", "path" to "Player.gd", "reason" to "Remove obsolete file")
                else -> JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content", "Done"))))
            }
        }, { mode, _ -> PermissionPolicy(mode, approvals.toList()) }, { project, category, scope ->
            approvals += RememberedApproval(project, category, scope)
        })
        session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.CONFIRM_RISKY, "fixture", "Edit speed", { false }, { _, _ -> "" }) { event ->
            if (event is RuntimeEvent.ToolRequested) {
                requests += event.request
                if (event.request.toolName == "edit_file") {
                    assertTrue(event.request.canRememberForProject)
                    assertTrue(session.respond(event.request, true, remember = true))
                } else {
                    assertFalse(event.request.canRememberForProject)
                    assertTrue(session.respond(event.request, false))
                }
            }
        }
        assertEquals(listOf("edit_file", "delete_file"), requests.map { it.toolName })
        assertTrue(workspace.resolve("Player.gd").readText().contains("240"))
        assertFalse(PermissionPolicy(PermissionMode.CONFIRM_RISKY, approvals).hasManagedProjectEditApproval("other"))
    }

    @Test fun duplicateReadBatchCanRecoverIntoARealWrite() = runBlocking {
        val workspace = folder.newFolder()
        var calls = 0
        val events = mutableListOf<RuntimeEvent>()
        val session = ManagedDshSession({ _, _, _, messages, _, _ ->
            when (calls++) {
                0, 1, 2 -> proposal("read-$calls", "list_files", "path" to ".")
                3 -> {
                    assertTrue(messages.toString().contains("identical read batch was already completed twice"))
                    proposal("write", "write_file", "path" to "next.txt", "content" to "saved")
                }
                else -> JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content", "Done"))))
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Write a file", { false }, { _, _ -> "" }) { events += it }
        assertEquals("saved", workspace.resolve("next.txt").readText())
        assertEquals(2, events.filterIsInstance<RuntimeEvent.ToolStarted>().count { it.toolName == "list_files" })
    }

    @Test fun sameReadBatchIsStoppedAndLiveExportContainsNoCredentials() = runBlocking {
        val workspace = folder.newFolder()
        var calls = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            proposal("read-${calls++}", "list_files", "path" to ".")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val error = runCatching {
            session.run("project", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Read", { false }, { _, _ -> "" }) {}
        }.exceptionOrNull()
        assertEquals("ORQEN_MANAGED_BUDGET: repeated_reads", error?.message)
        assertEquals(4, calls)
        val export = ChatTranscriptExport.activeRun(true, "In progress", "waiting_first_response",
            "Authorization: Bearer sk-fixture123456789012", 90L)
        assertTrue(export.contains("waiting_first_response · 90 s"))
        assertFalse(export.contains("sk-fixture"))
    }
}
