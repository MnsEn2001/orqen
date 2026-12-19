package com.orqen.harness.runtime

import android.content.Context
import com.orqen.harness.R
import com.orqen.harness.ui.AppStrings
import com.orqen.harness.ui.parseAntigravityModelList
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Drives agy's own OAuth commands; it never reads the resulting credentials. */
class AntigravityAuthController(
    private val context: Context,
    initiallySignedIn: Boolean,
    initialAccountEmail: String,
    private val onSignedInChanged: (Boolean, String?) -> Unit,
) {
    private val installer = RuntimeInstaller(context)
    private val mutableState = MutableStateFlow(
        AntigravityAuthState(
            status = if (initiallySignedIn) AntigravityAuthStatus.SIGNED_IN else AntigravityAuthStatus.SIGNED_OUT,
            message = initialAccountEmail.takeIf(String::isNotBlank)?.let { AppStrings.get(context, R.string.rt_agy_connected_as, it) },
            accountEmail = initialAccountEmail.takeIf(String::isNotBlank),
        ),
    )
    val state: StateFlow<AntigravityAuthState> = mutableState.asStateFlow()
    private fun str(@androidx.annotation.StringRes id: Int, vararg args: Any): String = AppStrings.get(context, id, *args)
    private val authOutput = File(context.cacheDir, "antigravity-auth-output.log")
    private val logoutOutput = File(context.cacheDir, "antigravity-logout-output.log")
    @Volatile private var process: Process? = null
    @Volatile private var codeSubmitted = false
    @Volatile private var codeSubmittedAt = 0L
    @Volatile private var loginMode = AntigravityLoginMode.TERMINAL
    @Volatile private var cancelledByUser = false
    private val loginLock = kotlinx.coroutines.sync.Mutex()

    init {
        // Remove output left by an app/process crash before starting a new OAuth flow.
        authOutput.delete()
        logoutOutput.delete()
        // The known token file is only a hint for startup recovery, not authoritative status.
        // agy's own storage may change, and only its status probe can classify the session.
    }

    private fun officialCredentialFile() = File(
        context.filesDir,
        "runtime/ubuntu/root/.gemini/antigravity-cli/antigravity-oauth-token",
    )

    fun hasOfficialCredential(): Boolean = officialCredentialFile().let { it.isFile && it.length() > 0L }

    suspend fun beginLogin() = withContext(Dispatchers.IO) {
        if (!loginLock.tryLock()) return@withContext
        cancelledByUser = false
        try {
            runOfficialLogin()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (!cancelledByUser) mutableState.value = AntigravityAuthState(
                AntigravityAuthStatus.ERROR, message = (error as? AuthFlowFailure)?.message ?: str(R.string.rt_agy_start_failed),
                canRecheck = (error as? AuthFlowFailure)?.recheck == true,
            )
        } finally {
            loginLock.unlock()
        }
    }

    /** Recheck the CLI's on-disk credential without starting another OAuth session. */
    suspend fun verifySavedSignIn() = withContext(Dispatchers.IO) {
        if (!loginLock.tryLock()) return@withContext
        cancelledByUser = false
        try {
            val email = mutableState.value.accountEmail
            mutableState.value = AntigravityAuthState(
                AntigravityAuthStatus.COMPLETING, message = str(R.string.rt_agy_checking_sign_in),
            )
            val verification = runCatching { installer.installedRuntime() }.getOrNull()
                ?.let { verifySignIn(it) } ?: AntigravitySignInCheck.UNKNOWN
            if (cancelledByUser) return@withContext
            publishVerification(verification, email)
        } finally {
            loginLock.unlock()
        }
    }

    private suspend fun runOfficialLogin() {
        if (process?.isAlive == true) return
        if (!installer.isAgentInstalled(com.orqen.harness.model.AgentKind.ANTIGRAVITY)) {
            mutableState.value = AntigravityAuthState(
                AntigravityAuthStatus.ERROR,
                message = str(R.string.rt_agy_install_first),
            )
            return
        }
        mutableState.value = AntigravityAuthState(AntigravityAuthStatus.STARTING, message = str(R.string.rt_agy_starting))
        codeSubmitted = false
        codeSubmittedAt = 0
        authOutput.delete()
        val runtime = installer.installedRuntime()
        val workspace = File(context.filesDir, "workspaces/antigravity-auth").apply { mkdirs() }
        val capabilities = probeLoginCapabilities(runtime, workspace)
        if (cancelledByUser) return
        loginMode = capabilities.mode
        if (loginMode == AntigravityLoginMode.COMMAND) {
            runCommandLogin(runtime, workspace, capabilities.status)
            return
        }
        runTerminalLogin(runtime, workspace, capabilities.status)
    }

    private suspend fun probeLoginCapabilities(runtime: InstalledRuntime, workspace: File): AntigravityLoginCapabilities {
        val probe = runAuthProbe(runtime, workspace, antigravityLoginHelpCommand(), LOGIN_PROBE_TIMEOUT_MS, 16_000)
        return if (probe == null) AntigravityLoginCapabilities(AntigravityLoginMode.TERMINAL, null)
            else antigravityLoginCapabilities(probe)
    }

    private suspend fun runAuthProbe(
        runtime: InstalledRuntime, workspace: File, command: List<String>, timeoutMillis: Long, outputLimit: Int,
    ): AntigravityAuthProbe? {
        val output = File(context.cacheDir, "antigravity-auth-probe-${System.nanoTime()}.log")
        val child = try {
            installer.process(runtime.proot, runtime.rootfs, workspace, mapOf("NO_COLOR" to "1"), command,
                guestWorkspacePath = AUTH_WORKSPACE, emulateHardLinks = false, outputFile = output,
                prepareAgentWorkspace = false, bindAgentBridge = false)
        } catch (cancelled: CancellationException) {
            output.delete()
            throw cancelled
        } catch (_: Exception) {
            output.delete()
            return null
        }
        process = child
        return try {
            child.outputStream.close()
            withTimeoutOrNull(timeoutMillis) {
                while (child.isAlive && !cancelledByUser) delay(80)
                if (cancelledByUser) null else AntigravityAuthProbe(child.waitFor(), output.readTailText(outputLimit))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } finally {
            if (child.isAlive) child.destroyForcibly()
            if (process === child) process = null
            output.delete()
        }
    }

    /** Non-interactive official login: don't wait for a terminal menu to be painted. */
    private suspend fun runCommandLogin(runtime: InstalledRuntime, workspace: File, supportsStatus: Boolean?) {
        val running = installer.process(runtime.proot, runtime.rootfs, workspace,
            mapOf("NO_COLOR" to "1"), AntigravityLoginMode.COMMAND.command(),
            guestWorkspacePath = AUTH_WORKSPACE, emulateHardLinks = false, outputFile = authOutput,
            prepareAgentWorkspace = false, bindAgentBridge = false)
        process = running
        val startedAt = android.os.SystemClock.elapsedRealtime()
        var previousSize = -1L
        var lastChangeAt = startedAt
        try {
            while (running.isAlive && !cancelledByUser) {
                val now = android.os.SystemClock.elapsedRealtime()
                val submittedAt = codeSubmittedAt
                if (submittedAt > 0L && now - submittedAt >= OAUTH_EXCHANGE_TIMEOUT_MS) {
                    // The exchange might finish server-side; allow a status recheck without a new code.
                    throw AuthFlowFailure(str(R.string.agy_login_exchange_timeout), recheck = true)
                }
                if (submittedAt == 0L && (now - startedAt >= OAUTH_FLOW_TIMEOUT_MS ||
                    now - startedAt >= OAUTH_START_TIMEOUT_MS &&
                        mutableState.value.status == AntigravityAuthStatus.STARTING)
                ) {
                    val noUrl = mutableState.value.status == AntigravityAuthStatus.STARTING
                    throw AuthFlowFailure(str(if (noUrl) R.string.agy_login_no_url else R.string.rt_agy_login_timed_out))
                }
                val size = authOutput.length()
                if (size != previousSize) {
                    lastChangeAt = now
                    previousSize = size
                } else if (size > 0 && now - lastChangeAt >= OAUTH_OUTPUT_SETTLE_MS &&
                    mutableState.value.status == AntigravityAuthStatus.STARTING
                ) {
                    publishAuthorizationUrl(authOutput.readTailText(40_000))
                }
                delay(80)
            }
            if (cancelledByUser) return
            val exit = running.waitFor()
            val output = authOutput.readTailText(8_000)
            if (exit != 0) {
                throw AuthFlowFailure(loginFailureMessage(output, exit, codeSubmitted))
            }
            mutableState.value = AntigravityAuthState(AntigravityAuthStatus.COMPLETING,
                message = str(R.string.rt_agy_checking_sign_in))
            val verification = verifySignIn(runtime, supportsStatus)
            if (cancelledByUser) return
            publishVerification(verification, extractSignedInEmail(output))
        } finally {
            if (running.isAlive) running.destroyForcibly()
            runCatching { running.outputStream.close() }
            authOutput.delete()
            process = null
            codeSubmitted = false
            codeSubmittedAt = 0
        }
    }

    private suspend fun runTerminalLogin(runtime: InstalledRuntime, workspace: File, supportsStatus: Boolean?) {
        val running = installer.process(
            runtime.proot,
            runtime.rootfs,
            workspace,
            // SSH selects agy's official manual browser URL + one-time code flow.
            // NativeSpawn supplies a real PTY; Orqen remains only the terminal.
            mapOf(
                "SSH_CONNECTION" to "127.0.0.1 1 127.0.0.1 1",
                "TERM" to "xterm-256color",
                "NO_COLOR" to "1",
            ),
            AntigravityLoginMode.TERMINAL.command(),
            guestWorkspacePath = AUTH_WORKSPACE,
            emulateHardLinks = false,
            outputFile = authOutput,
            pseudoTerminal = true,
            ptyRows = 40,
            ptyColumns = AUTH_PTY_COLUMNS,
        )
        process = running
        val native = running as? NativeSpawnProcess ?: run {
            running.destroy()
            process = null
            error("Unsupported Antigravity authentication process")
        }
        if (cancelledByUser) running.destroy()
        val startedAt = android.os.SystemClock.elapsedRealtime()
        var lastOutputAt = startedAt
        var offset = 0L
        val output = StringBuilder()
        var handshakeReplies = 0
        var lastHandshakeReplyLength = 0
        var loginMenuAdvanced = false
        var colorScreenCompleted = false
        var renderingScreenCompleted = false
        var privacyScreenCompleted = false
        var workspaceTrustCompleted = false
        var licenseAnswered = false
        try {
            while (!cancelledByUser && (running.isAlive || native.outputFile.length() > offset)) {
                val elapsed = android.os.SystemClock.elapsedRealtime() - startedAt
                if (elapsed >= OAUTH_FLOW_TIMEOUT_MS ||
                    elapsed >= OAUTH_START_TIMEOUT_MS && mutableState.value.status == AntigravityAuthStatus.STARTING) {
                    throw AuthFlowFailure(str(R.string.rt_agy_login_timed_out))
                }
                val available = native.outputFile.length() - offset
                if (available <= 0) {
                    if (mutableState.value.status == AntigravityAuthStatus.STARTING &&
                        elapsed - (lastOutputAt - startedAt) >= OAUTH_OUTPUT_SETTLE_MS
                    ) {
                        publishAuthorizationUrl(output.toString())
                    }
                    delay(80)
                    continue
                }
                val bytes = ByteArray(minOf(available, 16L * 1024).toInt())
                val count = RandomAccessFile(native.outputFile, "r").use { file ->
                    file.seek(offset)
                    file.read(bytes)
                }
                if (count <= 0) continue
                val readable = if (running.isAlive) completeTerminalUtf8Bytes(bytes, count) else count
                if (readable == 0) {
                    delay(40)
                    continue
                }
                offset += readable
                lastOutputAt = android.os.SystemClock.elapsedRealtime()
                output.append(bytes.decodeToString(0, readable))
                if (output.length > 100_000) {
                    val drop = output.length - 80_000
                    output.delete(0, drop)
                    lastHandshakeReplyLength = (lastHandshakeReplyLength - drop).coerceAtLeast(0)
                }
                val clean = sanitizeTerminalOutput(output.toString()).takeLast(40_000)
                // Antigravity's renderer asks a real terminal for DEC mode and
                // Kitty keyboard-protocol status before it paints its UI, and it
                // may ask again on every new screen. NativeSpawn is pipe-backed,
                // so answer the standard queries ourselves; `script` forwards
                // this to agy's PTY unchanged.
                val handshake = readTerminalQueries(output, lastHandshakeReplyLength)
                if (handshakeReplies < 12 && handshake.reply.isNotEmpty()) {
                    running.outputStream.write(handshake.reply.toByteArray())
                    running.outputStream.flush()
                    handshakeReplies++
                }
                lastHandshakeReplyLength = handshake.nextOffset
                if (!loginMenuAdvanced &&
                    mutableState.value.status == AntigravityAuthStatus.STARTING &&
                    isGoogleOAuthSelected(clean) &&
                    extractGoogleOAuthUrl(clean) == null
                ) {
                    // agy's TUI (Ink) runs the PTY in raw mode. In raw mode
                    // the kernel does not translate CR to LF, so we must send
                    // the byte Ink treats as the Enter key (0x0A) explicitly.
                    // A lone CR is mapped to the arrow-right key and only
                    // re-paints the menu, while a real terminal transmits
                    // CR LF on Enter, which Ink accepts even with raw input.
                    running.outputStream.write("\r\n".toByteArray())
                    running.outputStream.flush()
                    loginMenuAdvanced = true
                    if (mutableState.value.status == AntigravityAuthStatus.STARTING) {
                        mutableState.value = mutableState.value.copy(
                            message = str(R.string.rt_agy_oauth_selected),
                        )
                    }
                }
                // Google AI Pro / Workspace accounts get a license picker after OAuth. Quitting
                // agy there kept the token but never saved the license tier and project, so
                // the app showed "connected" while every task failed with "authentication
                // required" (#95). Accept the highlighted (first) license, as a user would.
                val licensePromptAt = latestLicensePrompt(clean)
                // Answer once: Ink repaints the picker, and a second Enter could confirm
                // something else on the next screen.
                if (!licenseAnswered && licensePromptAt >= 0 &&
                    clean.length - licensePromptAt > LICENSE_PROMPT_MIN_CHARS
                ) {
                    running.outputStream.write("\r\n".toByteArray())
                    running.outputStream.flush()
                    licenseAnswered = true
                    mutableState.value = mutableState.value.copy(
                        message = str(R.string.rt_agy_selecting_license),
                    )
                }
                if (clean.contains("Account ineligible", true)) {
                    throw AuthFlowFailure(str(R.string.rt_agy_account_ineligible, "-"))
                }
                if (isSignedInScreen(clean, licensePromptAt)) {
                    val email = extractSignedInEmail(clean)
                    mutableState.value = AntigravityAuthState(
                        AntigravityAuthStatus.COMPLETING,
                        message = str(R.string.rt_agy_checking_sign_in),
                    )
                    // agy shows its main screen before it has finished saving the
                    // account's tier and project next to the token. Newer releases
                    // discard a token without them, so killing agy right away left
                    // every later task with "authentication required". Let it
                    // settle, then quit cleanly. Orqen never reads that state.
                    awaitCredentialSettled(running)
                    runCatching {
                        running.outputStream.write("/quit\r\n".toByteArray())
                        running.outputStream.flush()
                    }
                    repeat(QUIT_WAIT_STEPS) {
                        if (!running.isAlive) return@repeat
                        delay(100)
                    }
                    if (running.isAlive) running.destroy()
                    // Confirm the sign-in works the way tasks use agy: headless,
                    // without a terminal, before calling the account connected.
                    val verification = verifySignIn(runtime, supportsStatus)
                    if (!cancelledByUser) publishVerification(verification, email)
                    break
                }
                if (!colorScreenCompleted && clean.contains("Choose your color scheme", true)) {
                    // Keep the official terminal color scheme selected by default.
                    running.outputStream.write("\r\n".toByteArray())
                    running.outputStream.flush()
                    colorScreenCompleted = true
                }
                if (!renderingScreenCompleted &&
                    clean.contains("no flickering (altscreen)", true) &&
                    clean.contains("Native Terminal experience (inline)", true)
                ) {
                    // Select inline rendering, which is the appropriate mode for
                    // Orqen's captured PTY output.
                    running.outputStream.write("\u001B[B\r\n".toByteArray())
                    running.outputStream.flush()
                    renderingScreenCompleted = true
                }
                if (!privacyScreenCompleted &&
                    clean.contains("Terms of Service & Data Use", true) &&
                    clean.contains("help improve Antigravity CLI", true)
                ) {
                    // Optional interaction-data collection is selected by default.
                    // Orqen uses the privacy-preserving choice: Space clears
                    // the checkbox, then two Tabs focus Done and Enter confirms.
                    val optOutAndFinish = if (clean.contains("[x] Yes", true)) {
                        " \t\t\r\n"
                    } else {
                        "\t\t\r\n"
                    }
                    running.outputStream.write(optOutAndFinish.toByteArray())
                    running.outputStream.flush()
                    privacyScreenCompleted = true
                    mutableState.value = mutableState.value.copy(
                        message = str(R.string.rt_agy_finishing_setup),
                    )
                }
                if (!workspaceTrustCompleted &&
                    clean.contains("Do you trust the contents of this project", true) &&
                    clean.contains("Yes, I trust this folder", true)
                ) {
                    // The authentication workspace is created and owned privately
                    // by Orqen and contains no user project files.
                    running.outputStream.write("\r\n".toByteArray())
                    running.outputStream.flush()
                    workspaceTrustCompleted = true
                }
                if (clean.contains("authentication failed", true) || clean.contains("failed to exchange", true)) {
                    throw AuthFlowFailure(str(R.string.rt_agy_auth_failed))
                }
            }
            if (!cancelledByUser && isPendingAntigravitySignIn(mutableState.value.status)) {
                val exit = running.waitFor()
                if (!codeSubmitted && mutableState.value.status == AntigravityAuthStatus.STARTING)
                    throw AuthFlowFailure(str(R.string.rt_agy_closed_early, exit))
                else throw AuthFlowFailure(str(R.string.rt_agy_login_ended))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (!cancelledByUser && mutableState.value.status != AntigravityAuthStatus.SIGNED_IN) {
                mutableState.value = AntigravityAuthState(
                    AntigravityAuthStatus.ERROR,
                    message = (error as? AuthFlowFailure)?.message ?: str(R.string.rt_agy_sign_in_failed),
                )
            }
        } finally {
            if (running.isAlive) running.destroy()
            runCatching { running.outputStream.close() }
            native.outputFile.delete() // OAuth terminal output is intentionally ephemeral.
            process = null
            codeSubmitted = false
            codeSubmittedAt = 0
        }
    }

    private fun publishAuthorizationUrl(output: String) {
        val url = extractGoogleOAuthUrl(output) ?: return
        if (cancelledByUser) return
        val starting = mutableState.value
        if (starting.status != AntigravityAuthStatus.STARTING) return
        mutableState.compareAndSet(starting, AntigravityAuthState(
            AntigravityAuthStatus.AWAITING_CODE,
            authorizationUrl = url,
            message = str(R.string.rt_agy_finish_sign_in),
        ))
    }

    private class AuthFlowFailure(message: String, val recheck: Boolean = false) : Exception(message)

    /** Waits until agy has written its credential file and stopped changing it. */
    private suspend fun awaitCredentialSettled(running: Process) {
        val credential = officialCredentialFile()
        var lastSignature = -1L to -1L
        var stableSince = 0L
        val startedAt = System.currentTimeMillis()
        while (running.isAlive && System.currentTimeMillis() - startedAt < CREDENTIAL_SETTLE_TIMEOUT_MS) {
            delay(250)
            // Watch agy's whole state directory: the license tier and project are written
            // next to the token, sometimes after it.
            val signature = if (credential.isFile) {
                val files = credential.parentFile?.walkTopDown()?.filter(File::isFile)?.toList().orEmpty()
                files.sumOf(File::length) to (files.maxOfOrNull(File::lastModified) ?: -1L)
            } else {
                -1L to -1L
            }
            val now = System.currentTimeMillis()
            if (signature != lastSignature) {
                lastSignature = signature
                stableSince = now
            } else if (signature.first > 0L && now - stableSince >= CREDENTIAL_STABLE_MS) {
                return
            }
        }
    }

    private suspend fun verifySignIn(runtime: InstalledRuntime, supportsStatus: Boolean? = null): AntigravitySignInCheck {
        val workspace = File(context.filesDir, "workspaces/antigravity-auth").apply { mkdirs() }
        val preferred = supportsStatus ?: probeLoginCapabilities(runtime, workspace).status
            ?: return AntigravitySignInCheck.UNKNOWN
        return verifyAntigravityAuthentication(preferred) { command ->
            runAuthProbe(runtime, workspace, command, SIGN_IN_CHECK_TIMEOUT_MS, 8_000)
        }
    }

    private fun publishVerification(verification: AntigravitySignInCheck, email: String?) {
        when (verification) {
            AntigravitySignInCheck.SIGNED_IN -> {
                onSignedInChanged(true, email)
                mutableState.value = AntigravityAuthState(
                    AntigravityAuthStatus.SIGNED_IN,
                    message = email?.let { str(R.string.rt_agy_connected_as, it) }
                        ?: str(R.string.rt_agy_google_connected),
                    accountEmail = email,
                )
            }
            AntigravitySignInCheck.SIGNED_OUT -> {
                onSignedInChanged(false, null)
                mutableState.value = AntigravityAuthState(
                    AntigravityAuthStatus.SIGNED_OUT, message = str(R.string.rt_agy_sign_in_not_kept),
                )
            }
            AntigravitySignInCheck.UNKNOWN -> {
                // A transient check failure isn't logout or an instruction to re-enter the code.
                mutableState.value = AntigravityAuthState(
                    AntigravityAuthStatus.ERROR, message = str(R.string.rt_agy_check_unavailable),
                    accountEmail = email, canRecheck = true,
                )
            }
        }
    }

    private fun loginFailureMessage(output: String, exit: Int, submitted: Boolean): String =
        when (classifyAntigravityLoginFailure(output)) {
            AntigravityLoginFailure.CODE -> str(R.string.agy_login_code_rejected)
            AntigravityLoginFailure.ACCOUNT -> str(R.string.agy_login_account_unavailable)
            AntigravityLoginFailure.NETWORK -> str(R.string.agy_login_network_failed)
            AntigravityLoginFailure.STORAGE -> str(R.string.agy_login_storage_failed)
            AntigravityLoginFailure.OTHER -> if (submitted) str(R.string.rt_agy_auth_failed) else str(R.string.rt_agy_closed_early, exit)
        }

    @Synchronized
    fun submitCode(code: String) {
        val value = code.trim()
        require(AUTH_CODE.matches(value)) { str(R.string.agy_code_invalid) }
        check(!cancelledByUser && !codeSubmitted &&
            mutableState.value.status == AntigravityAuthStatus.AWAITING_CODE
        ) { str(R.string.rt_agy_session_expired) }
        val running = process ?: error(str(R.string.rt_agy_start_again))
        check(running.isAlive) { str(R.string.rt_agy_session_expired) }
        // Mark the submission before writing. A fast CLI exit must not be able to overwrite
        // the success/failure state with a late "submitting" update.
        codeSubmittedAt = android.os.SystemClock.elapsedRealtime().coerceAtLeast(1L)
        codeSubmitted = true
        mutableState.value = mutableState.value.copy(
            status = AntigravityAuthStatus.COMPLETING,
            authorizationUrl = null,
            message = str(R.string.rt_agy_completing),
        )
        try {
            running.outputStream.write(loginMode.codeInput(value))
            running.outputStream.flush()
        } catch (_: java.io.IOException) {
            running.destroy()
            error(str(R.string.rt_agy_session_expired))
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        process?.destroy()
        val previousEmail = mutableState.value.accountEmail
        mutableState.value = AntigravityAuthState(
            status = AntigravityAuthStatus.STARTING,
            message = str(R.string.rt_agy_signing_out),
            accountEmail = previousEmail,
        )
        try {
            // Under Android PRoot agy deliberately uses this file instead of a
            // Linux Secret Service keyring. Deleting this exact app-private file
            // is the deterministic equivalent of agy's /logout; its contents are
            // never read, copied, or logged by Orqen.
            val credential = officialCredentialFile()
            if (credential.exists()) {
                check(credential.delete()) {
                    str(R.string.rt_agy_remove_credential_failed)
                }
            }
            check(!hasOfficialCredential()) { str(R.string.rt_agy_logout_incomplete) }
            onSignedInChanged(false, null)
            mutableState.value = AntigravityAuthState(AntigravityAuthStatus.SIGNED_OUT, message = str(R.string.rt_agy_signed_out))
        } catch (error: Throwable) {
            mutableState.value = AntigravityAuthState(
                status = AntigravityAuthStatus.SIGNED_IN,
                message = error.message?.take(240) ?: str(R.string.rt_agy_logout_failed),
                accountEmail = previousEmail,
            )
            throw error
        } finally {
            process = null
            logoutOutput.delete()
        }
    }

    @Synchronized
    fun cancel() {
        cancelledByUser = true
        process?.destroy()
        mutableState.value = AntigravityAuthState(AntigravityAuthStatus.SIGNED_OUT,
            message = str(R.string.agy_login_cancelled))
    }

    fun invalidateSession(message: String) {
        onSignedInChanged(false, null)
        mutableState.value = AntigravityAuthState(AntigravityAuthStatus.ERROR, message = message)
    }
}

/** Recognize only a visibly selected Google option, independently of optional PTY queries. */
internal fun isGoogleOAuthSelected(output: String): Boolean {
    val clean = sanitizeTerminalOutput(output).takeLast(8_000)
    val menu = GOOGLE_LOGIN_MENU.findAll(clean).lastOrNull() ?: return false
    return GOOGLE_OAUTH_OPTION.containsMatchIn(clean.substring(menu.range.last + 1).take(1200))
}

internal fun isOfficialAntigravityOAuthUrl(candidate: String): Boolean = runCatching {
    val url = java.net.URI(candidate)
    val params = url.rawQuery.orEmpty().split('&')
        .map { it.substringBefore('=') to it.substringAfter('=', "") }
    val keys = params.map { it.first }
    url.scheme == "https" && url.host == "accounts.google.com" &&
        url.userInfo == null && url.port in setOf(-1, 443) && url.rawFragment == null &&
        url.rawPath in setOf("/o/oauth2/auth", "/o/oauth2/v2/auth") &&
        keys.distinct().size == keys.size &&
        REQUIRED_OAUTH_KEYS.all { key -> params.any { it.first == key && it.second.isNotEmpty() } }
}.getOrDefault(false)

internal fun extractGoogleOAuthUrl(output: String): String? {
    val tail = output.takeLast(40_000)
    OAUTH_HYPERLINK.findAll(tail).map { it.groupValues[1] }
        .firstOrNull(::isOfficialAntigravityOAuthUrl)?.let { return it }
    val clean = sanitizeTerminalOutput(tail)
    // Consider each exact Google endpoint, not arbitrary HTTPS URLs. Strip only
    // terminal row breaks inside a candidate and keep its complete query intact.
    for (match in GOOGLE_OAUTH_START.findAll(clean)) {
        val rows = clean.substring(match.range.first, minOf(clean.length, match.range.first + 4096))
            .lineSequence().take(24).iterator()
        var candidate = ""
        var previousCouldWrap = false
        while (rows.hasNext()) {
            val raw = rows.next()
            val row = raw.trim()
            if (candidate.isNotEmpty() && isOfficialAntigravityOAuthUrl(candidate) &&
                !row.startsWith('&') && !(previousCouldWrap && SAFE_STATE_CONTINUATION.matches(row))
            ) break
            val token = OAUTH_QUERY_TOKEN.find(row)?.value ?: break
            // On continuation lines, words followed by spaces are instructions,
            // not URI pieces. The first row can end before a same-line prompt.
            if (candidate.isNotEmpty() && token.length != row.length) break
            candidate += token
            previousCouldWrap = raw.length == AUTH_PTY_COLUMNS
            if (token.length != row.length) break
        }
        if (isOfficialAntigravityOAuthUrl(candidate) && !previousCouldWrap) return candidate
    }
    return null
}

internal enum class AntigravitySignInCheck { SIGNED_IN, SIGNED_OUT, UNKNOWN }

internal data class AntigravityAuthProbe(val exitCode: Int, val output: String)
internal data class AntigravityLoginCapabilities(val mode: AntigravityLoginMode, val status: Boolean?)

internal fun antigravityLoginCapabilities(probe: AntigravityAuthProbe): AntigravityLoginCapabilities {
    val mode = antigravityLoginMode(probe.exitCode, probe.output)
    val help = sanitizeTerminalOutput(probe.output)
    val flag = Regex("(?m)^\\s*--status(?=\\s|,|$)").containsMatchIn(help)
    val isHelp = Regex("(?im)^.*usage:").containsMatchIn(help)
    return AntigravityLoginCapabilities(mode, when {
        probe.exitCode != 0 || !isHelp -> null
        else -> flag && mode == AntigravityLoginMode.COMMAND
    })
}

internal fun antigravityStatusCommand(): List<String> =
    listOf(RuntimeInstaller.AGY_GUEST_PATH, "login", "--status")

internal suspend fun verifyAntigravityAuthentication(
    supportsOfficialStatus: Boolean,
    probe: suspend (List<String>) -> AntigravityAuthProbe?,
): AntigravitySignInCheck {
    if (!supportsOfficialStatus) {
        val response = probe(listOf(RuntimeInstaller.AGY_GUEST_PATH, "models"))
            ?: return AntigravitySignInCheck.UNKNOWN
        return antigravitySignInCheck(response.output, response.exitCode)
    }
    val response = probe(antigravityStatusCommand()) ?: return AntigravitySignInCheck.UNKNOWN
    val clean = sanitizeTerminalOutput(response.output)
    // This is the dedicated official status command, whose 0 exit means signed in.
    // A status command that could not run must not fall back to model entitlement or cached output.
    return when {
        response.exitCode == 1 && AGY_SIGNED_OUT_MARKERS.any { clean.contains(it, ignoreCase = true) } ->
            AntigravitySignInCheck.SIGNED_OUT
        response.exitCode == 0 && !Regex("(?im)^\\s*(?:error|usage|fatal)\\b")
            .containsMatchIn(clean) && AGY_SIGNED_OUT_MARKERS.none { clean.contains(it, ignoreCase = true) } ->
            AntigravitySignInCheck.SIGNED_IN
        else -> AntigravitySignInCheck.UNKNOWN
    }
}

internal enum class AntigravityLoginFailure { CODE, ACCOUNT, NETWORK, STORAGE, OTHER }

/** Match symptoms, not values. No native output (possibly containing secrets) is returned. */
internal fun classifyAntigravityLoginFailure(output: String): AntigravityLoginFailure {
    val clean = sanitizeTerminalOutput(output).lowercase(java.util.Locale.ROOT)
    fun mentions(vararg markers: String) = markers.any { it in clean }
    return when {
        mentions("invalid_grant", "invalid authorization code", "authorization code has expired", "already used",
            "invalid code verifier", "bad_verification_code") -> AntigravityLoginFailure.CODE
        mentions("account ineligible", "account is not eligible", "access_denied", "admin_policy_enforced",
            "organization policy", "not available in your country", "not supported for this account") -> AntigravityLoginFailure.ACCOUNT
        mentions("network is unreachable", "no such host", "name resolution", "connection reset",
            "connection refused", "timed out", "deadline exceeded", "tls handshake", "certificate signed by unknown") ->
            AntigravityLoginFailure.NETWORK
        mentions("failed to save credential", "could not save credential", "failed to write credential",
            "failed to store token", "credential store is unavailable", "failed to store credential",
            "permission denied while saving") -> AntigravityLoginFailure.STORAGE
        else -> AntigravityLoginFailure.OTHER
    }
}

/**
 * Legacy login fallback and independent model catalog diagnostic. Not the authoritative
 * authentication check on versions with the documented login --status command.
 */
internal fun antigravitySignInCheck(output: String, exitCode: Int): AntigravitySignInCheck {
    val value = output.replace(Regex("\\s+"), " ")
    return when {
        AGY_SIGNED_OUT_MARKERS.any { value.contains(it, ignoreCase = true) } -> AntigravitySignInCheck.SIGNED_OUT
        exitCode == 0 && parseAntigravityModelList(sanitizeTerminalOutput(output).lineSequence()).isNotEmpty() ->
            AntigravitySignInCheck.SIGNED_IN
        else -> AntigravitySignInCheck.UNKNOWN
    }
}

private val AGY_SIGNED_OUT_MARKERS = listOf(
    "please sign in",
    "sign in required",
    "authentication required",
    "not logged in",
    "not logged into",
    "not signed in",
)

internal fun isPendingAntigravitySignIn(status: AntigravityAuthStatus): Boolean =
    status in setOf(AntigravityAuthStatus.STARTING, AntigravityAuthStatus.AWAITING_CODE, AntigravityAuthStatus.COMPLETING)

internal enum class AntigravityLoginMode {
    COMMAND, TERMINAL;

    fun command(): List<String> = listOf(RuntimeInstaller.AGY_GUEST_PATH) +
        if (this == COMMAND) listOf("login", "--no-browser") else emptyList()

    fun codeInput(code: String): ByteArray = (code + if (this == COMMAND) "\n" else "\r\n").toByteArray()
}

internal fun antigravityLoginHelpCommand(): List<String> =
    listOf(RuntimeInstaller.AGY_GUEST_PATH, "login", "--help")

internal fun antigravityLoginMode(exitCode: Int, helpOutput: String): AntigravityLoginMode {
    val clean = sanitizeTerminalOutput(helpOutput)
    val hasLoginUsage = Regex("(?im)^.*usage:.*\\b(?:agy|antigravity)\\s+login\\b").containsMatchIn(clean)
    val hasNoBrowserFlag = Regex("(?m)^\\s*(?:-[A-Za-z],\\s*)?--no-browser(?=\\s|,|$)").containsMatchIn(clean)
    return if (exitCode == 0 && hasLoginUsage && hasNoBrowserFlag) AntigravityLoginMode.COMMAND
        else AntigravityLoginMode.TERMINAL
}

private const val AUTH_WORKSPACE = "/workspace/antigravity-auth"
private const val LOGIN_PROBE_TIMEOUT_MS = 10_000L
private const val OAUTH_START_TIMEOUT_MS = 90_000L
private const val OAUTH_FLOW_TIMEOUT_MS = 10 * 60_000L
private const val OAUTH_EXCHANGE_TIMEOUT_MS = 90_000L
private const val CREDENTIAL_SETTLE_TIMEOUT_MS = 20_000L
private const val CREDENTIAL_STABLE_MS = 5_000L
private const val QUIT_WAIT_STEPS = 100 // 10 seconds
private const val SIGN_IN_CHECK_TIMEOUT_MS = 90_000L

private const val LICENSE_PROMPT_MIN_CHARS = 40

/** Index of the most recent license-picker prompt, or -1. */
internal fun latestLicensePrompt(output: String): Int = maxOf(
    output.lastIndexOf("Select available license", ignoreCase = true),
    output.lastIndexOf("Select License", ignoreCase = true),
)

/**
 * After a license prompt only agy's real main screen ("? for shortcuts") counts: the picker
 * itself lists "Google AI Pro" and used to be mistaken for a finished sign-in.
 */
internal fun isSignedInScreen(output: String, licensePromptAt: Int = latestLicensePrompt(output)): Boolean {
    if (output.contains("Account ineligible", true)) return false
    if (licensePromptAt >= 0) {
        return output.substring(licensePromptAt).contains("for shortcuts", true)
    }
    return output.contains("for shortcuts", true) ||
        (output.contains("Antigravity CLI", true) && output.contains("Google AI", true))
}

private fun extractSignedInEmail(output: String): String? =
    Regex("[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", RegexOption.IGNORE_CASE)
        .findAll(output)
        .map { it.value }
        .firstOrNull { !it.endsWith(".apps.googleusercontent.com", ignoreCase = true) }

private val GOOGLE_LOGIN_MENU = Regex(
    "(?i)(?:select|choose)[\\t ]+(?:(?:a|your)[\\t ]+)?(?:login|log[ -]in|sign[ -]in|authentication)[\\t ]+(?:method|option)",
)
private val GOOGLE_OAUTH_OPTION = Regex(
    "(?im)(?:^|[\\r\\n])[^\\S\\r\\n]*[>❯›▸▶→][\\t ]*(?:[1-9][.)][\\t ]*)?Google[\\t ]+OAuth\\b",
)
private val OAUTH_HYPERLINK = Regex("\u001B\\]8;[^;\\u0007]{0,256};([^\\u0007\\u001B]{1,4096})(?:\u0007|\u001B\\\\)")
private val GOOGLE_OAUTH_START = Regex("https://accounts\\.google\\.com(?::443)?/o/oauth2/")
private val OAUTH_QUERY_TOKEN = Regex("^[A-Za-z0-9._~:/?@!$&()*+,;=%\\-]+")
private val REQUIRED_OAUTH_KEYS = setOf("client_id", "code_challenge", "state")
private val AUTH_CODE = Regex("[A-Za-z0-9._~+/=-]{1,2048}")
private const val OAUTH_OUTPUT_SETTLE_MS = 300L

private const val AUTH_PTY_COLUMNS = 120
private val SAFE_STATE_CONTINUATION = Regex("[A-Za-z0-9._~\\-]{1,120}")
private val TERMINAL_QUERY = Regex("\u001B\\[\\?(?:u|202[67]\\x24p)")
internal data class AntigravityTerminalQueries(val nextOffset: Int, val reply: String)
internal fun readTerminalQueries(output: CharSequence, offset: Int): AntigravityTerminalQueries {
    val matches = TERMINAL_QUERY.findAll(output, offset.coerceIn(0, output.length)).take(12).toList()
    val reply = matches.distinctBy { it.value }.joinToString("") {
        when (it.value) {
            "\u001B[?u" -> "\u001B[?1u"
            "\u001B[?2026\$p" -> "\u001B[?2026;1\$y"
            else -> "\u001B[?2027;1\$y"
        }
    }
    // Retain possible prefix of a control query split across file chunks.
    return AntigravityTerminalQueries(maxOf(offset, matches.lastOrNull()?.range?.last?.plus(1) ?: 0,
        (output.length - 8).coerceAtLeast(0)), reply)
}

internal fun completeTerminalUtf8Bytes(bytes: ByteArray, count: Int): Int {
    if (count == 0) return 0
    var lead = count - 1
    while (lead >= 0 && bytes[lead].toInt() and 0xc0 == 0x80) lead--
    if (lead < 0) return count
    val first = bytes[lead].toInt() and 0xff
    val size = when (first) {
        in 0xc2..0xdf -> 2
        in 0xe0..0xef -> 3
        in 0xf0..0xf4 -> 4
        else -> 1
    }
    return if (count - lead < size) lead else count
}

private val AUTH_ANSI = Regex("\\u001B(?:\\][^\\u0007]*(?:\\u0007|\\u001B\\\\)|\\[[0-?]*[ -/]*[@-~]|[()][A-Z0-9])")
private fun sanitizeTerminalOutput(text: String): String = text
    .replace(AUTH_ANSI, "")
    .filter { it == '\n' || it == '\r' || it == '\t' || it.code >= 0x20 }
