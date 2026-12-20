# ปัญหาที่พบ / Known issues

## 1.3.16
- Installing pnpm from the managed file chat did not grant an execution lane. A new constrained verification tool addresses local TypeScript/Vitest only. Arbitrary pnpm commands, dependency installation, untrusted test code, production credentials, Neon integration tests, Android/iOS builds, CI and deployment still require their appropriate tooling.
- A missing Node runtime or local dependency, changed manifest/config/test/binary, refusal, timeout, output limit, stale scope, or exit without evidence must not be reported as a passing check. Existing open plans may need a manual resume; general functional/deployment steps do not close on a TypeScript or single-file Vitest result.

## 1.3.15
- GIT-LINK was reported from an app-private checkout. The previous validator could not pass a recognized PRoot pair whose original absolute paths were stale, and its repair ran only after push review. The report did not identify the actual paths on-device.
- The local Files action supports verified same-project PRoot loose objects only. Linked Git directories, external buckets, shared object stores, missing backing files, invalid content, and unrelated links are intentionally not rewritten. No re-clone/reset fallback and no auto-publish.
- If a repair cannot be verified, retain the original checkout and its unpushed commits. Distinguish local recovery from later remote/authentication/branch outcomes.

## 1.3.14
- A Velnox trace showed a real code-writing lane that could not dispatch Git; Full Access cannot add a missing tool. Direct, standalone owner Push messages now reach the built-in review. Explanations, quoted/replayed/model text and compound instructions do not publish. Force pushes are not supported.
- YAML and CSV lookups were reported unavailable because they were missing from the text search allowlist. YAML syntax parsing is separate from schema validation, TypeScript typechecking, database migrations, CI runs and live deployments.
- The exact writable progress note was not eligible for recovery, producing an unchanged-file failure at maximum permission. The exception is exact and case-sensitive and does not permit editing all dot paths.
- Live provider/MCP, Android UI and the owner's production workspace are not established by these changes. No Velnox files, GitHub repo or workflow were changed on the owner's behalf.

## 1.3.13
- Project Chat could hit the 16-call threshold after earlier operations had already succeeded, then appear to need another resume. For 17–64 calls it now dispatches at most 16 and returns explicit not-executed outcomes for the rest. A still larger repeated envelope or repeated no-progress is not an unbounded retry.
- Ordinary `.sql` files were absent from the verified recovery allowlist. Updated the existing private-copy rules for ordinary SQL only; protected dot paths, secret paths, cross-project moves and unverified overwrites remain blocked. The exact file blamed by the handset report was not recorded there.
- Protected paths may still require an owner-controlled workflow. Saved plans with undeclared prerequisites stay in order unless the owner explicitly defers the current blocked step. On new plans, downstream work requiring that step cannot silently advance. Velnox’s actual checkout and Git metadata were not opened or changed.
- A connected GitHub account does not establish local Git metadata integrity. The new code tells the owner which validation rejected the checkout. No live GitHub account, physical device, production deployment or guarantee that all external dependencies work.

## 1.3.12
- Velnox's reported run lacked a workspace move/Git execution capability; the exact provider/session trace and actual handset checkout were unavailable. This release does not move Velnox or run its script.
- The scoped move refuses pre-existing destinations, protected children, unexpected filesystem identities, and unsupported no-overwrite primitives. Move individual allowed groups, or hand off remaining protected paths/manual Git checks without reporting them as verified.
- No arbitrary shell, raw Git status tool for Project Chat, or generic modification of hidden workflow paths. An external provider that omits all evidence cannot be verified from its prose.
- The Global write-input limit of 5,500 characters was not the Project Chat exact-edit file-size limit. Search now distinguishes complete scans from partial or unavailable coverage; it does not claim earlier provider/index logs were recovered.

## 1.3.11
- The actual Central Chat tab still followed animated IME pixels in 1.3.10. Use the Android-reported animation target on keyboard open without changing the OS keyboard animation or other tabs. Time-to-focus on the reported Xiaomi handset remains unmeasured.
- GitHub workflows with an existing push trigger run on GitHub, even if Orqen does not start or watch a build. The Files options do not rewrite workflows, skip repository-wide checks, force a branch, or blindly dispatch manual pipelines.
- Previous app Git operations used PRoot link emulation, which can leave Git loose-object links rejected by Files Push. Repair the exact known same-bucket shape after binding and destination review; retain unknown Git layouts and remote/authentication errors as separate blockers. Physical handset metadata has not been inspected.

## 1.3.10
- Central AI Chat still had its own keyboard inset and a forward transcript with forced scroll on new rows/busy transitions even after Home's keyboard work. One root inset plus a bottom-anchored transcript replaces that arrangement. Hardware keyboard animation/smoothness still needs testing on the reported Xiaomi device.
- Orqen's standard clone writes `remote.origin.tagOpt = --no-tags` and the fork clone route can add a fetch-only upstream. The 1.3.9 Files Push allowlist rejected these as unsupported. Preserve `origin` destination review and reject unsafe settings; do not remove or rewrite the user's Git config.
- Runtime diagnostics displayed the legacy DeepSeek Harness selection as the runtime name even when the built-in engine handled the probe. Provider/model naming and real external package names are intentionally unchanged.

## 1.3.9
- Previously the legacy main Files path generated a fixed temporary Git script and the Terminal process was globally held. Removed that production push path and made terminal ownership project-scoped.
- CI runs triggered by Files Push in separate repositories can be watched independently; a second watcher never hijacks a first project's repair. Fresh explicit Android Build and automatic source repair retain one foreground admission slot. If the second project already has an exact active run, explicit Build can observe it, but does not guess a run or dispatch again.
- No real handset process, GitHub account, or GitHub-hosted parallel pipeline was used for verification.

## 1.3.8
- Previous failures could be lost to other agents. Primary and parallel terminal failures now save a bounded immutable report, scoped to the exact workspace, separate from auto-push. Reports only classify known conditions and suggest the next check; they do not replace the task journal, raw diagnostics, or live verification.
- Provider management required an extra settings summary step; the Dashboard and Settings now use direct entry points. Hardware behavior is not yet verified.

## 1.3.7
- An unset permission appeared as maximum, and an older explicit maximum setting could lack a separate recovery bit. Use the actual saved grant for supported file changes, with verified copies, scope checks, and live revocation; lower levels keep review for risky edits.
- Missing on-device Node.js or pnpm can be handled through registered private installers. PostgreSQL server and Xcode are not provided by this installer; Xcode needs macOS. Installing a tool does not verify the app or run its tests.
- Ordinary project tools still cannot change .github/workflows or credentials. Flutter setup writes one fixed no-deploy workflow only; conflicting/custom files are not overwritten. GitHub provenance and actual runner behavior still need live verification.

## 1.3.6 — Android icon menu missing / outcome flicker
- In 1.3.5 the usual Android workspace icon opened a status popup with no path to the signing dialog or rebuild shortcut. The Android app icon now opens the full-screen build console; **Signing key** is a visible tab.
- Build state could change as the UI asynchronously compared installed APK metadata and rebuilt its record. The Android badge no longer performs that comparison. The record selector compares scoped build start times, not polling/inspection times; status freshness still matters for active runs.
- Local signing requires installed Android build tools and an existing key whose certificate matches. Custom GitHub workflows manage their own secrets. Physical handset and live GitHub Actions remain unverified.

## 1.3.5
- Files push previously watched without entering the repair loop, and build could reuse the prior completed run. The active scoped route now follows actual Actions evidence.
- Busy/offscreen projects are watched without starting a repair agent. Missing or custom workflows and GitHub signing permissions are not silently reconfigured. JKS depends on the runtime provider. A new certificate cannot replace a different installed signing identity.
- Live GitHub Actions and real handset format support/install-over still require testing.

## 1.3.4 — Repeated maximum-access approvals and delegated-only Global work
- Cause: REVIEW/private read policies and managed MCP always asked independently of explicit highest access; Global offered read/dispatch but no direct bounded editable file route. Per-project change deduplication prevented more than one direct mutation in a turn.
- Implemented explicit maximum gate, checked MCP automation, direct file/chats, curated install, per-action deduplication, typed project delete confirmation. Root binding, permission revocation, active work lock, recovery and receipt verification remain.
- Open limitations: direct text edits have size/path limits; concurrent writes to one workspace are serialized; unknown or opaque command and externally mediated deletion are not auto-approved. Remote server semantics, physical-device UI, and provider-specific tool calling need real tests. No claim of fully autonomous arbitrary Android access or crash-free operation.

## 1.3.3 — Voice interruption waits after TTS stops
- Report: speaking over AI stops audio, but the assistant does not process continued speech until a pause/manual interruption.
- Identified in source: external audio pipe remained open after recognition of a novel partial, and the interruption watchdog then allowed up to 80 seconds; final results could be delayed by engines that wait for EOF. Device-specific behavior has not been reproduced here.
- Remediation: retain the lead-in and continuous audio candidate; request external-audio segmented recognition; local adaptive speech endpoint closes the pipe after sustained quiet, then waits only a bounded final interval; combine final segments once, never execute partial hypotheses. If no final arrives, reopen the normal mic without a manual tap. Cancel stale callbacks by ticket and retain permission/audio-focus guards. Treat physical results as unverified.
- Some Android engines ignore external audio/segmented mode or lack AEC; speaker echo protection remains mandatory. Earpiece has legacy fallback; unsupported speaker may require explicit microphone control. Long uninterrupted speech and third-party/OEM ASR must be checked on device.
- Model-specific tool support, provider outages, truly live duplex speech-to-speech and app-wide crash/FPS guarantees remain outside this release's verified scope.

## 1.3.2 — Keyboard motion
- Identified: IME pixel reads in large composables caused repeated recomposition, conditional removal of the navigation bar changed height abruptly, nested padding could count the same bottom inset twice, and concurrent draft persistence hit the UI thread.
- Addressed in code: layout-phase IME extent, consumed scaffold insets, busy-only observers and serialized background draft writes. Actual smoothness on the reported device is still open until it is tested.
- Quick Terminal retains its intentional expansion on keyboard visibility, now observes only the boolean transition. Physical IME animation/scroll anchoring and behavior with third-party keyboards remain to be validated.

## 1.3.1 — Dashboard follow-through
- Global text turns formerly belonged to the screen composition. The ViewModel now owns the turn across root-tab and workspace changes; actual tests are recorded in VERIFICATION.md. This is not process-death replay or unattended Cloud execution.
- New dashboard and tab UX still need real-device dark/light, small-screen/IME, voice and live-provider checks. Dashboard labels fall back to English for other locales.
- Prior Companion constraints, limited compatible scheduled project routes and lack of a deployed 24/7 cloud worker remain unchanged.

## 1.3.0 — Companion limits
- Earlier SDK/JDK setup failures were resolved for the filtered Release test run: 27 tests passed. On-device and live-provider behavior still needs validation.
- Android may defer notifications or stop the application host; scheduled project work waits for a compatible attached host. No unattended Cloud machine or guaranteed 24/7 runtime has been deployed.
- Scheduled project runs support the existing compatible Managed API queue only, with explicit route/permission review. Full account/CLI autonomy and external application plugins are separate work.
- Goal completion is unverified until independently checked in the originating project. Missing receipts require review, not automatic replay. Live provider, physical Android notification/restart and UI accessibility testing remain open.

## 1.2.51
- ก่อนหน้านี้เลือกหลายรายการเพื่อลบไม่ได้และย้ายข้อมูลจากโฟลเดอร์อัปโหลดไปวางทับโครงสร้างเดิมไม่ได้ รุ่นนี้มีรีวิวก่อนลบ และขออนุมัติแยกก่อนรวมไฟล์ชื่อซ้ำ
- การชนกันของไฟล์กับโฟลเดอร์และพาธที่ถูกป้องกันยังหยุดงานก่อนทำการเปลี่ยนแปลง ไม่มีการหมุนพฤติกรรมลบเป็นการพุช Git และการย้อนกลับไม่รับประกันเมื่อโปรเซสถูกฆ่า
- Previously, Git clone with an explicit default branch failed when a remote repository had no commits. The bounded fallback verifies no HEAD or refs before linking that exact unborn branch; the public URL path remains a regular branchless clone.

## 1.2.50
- 1.2.49 compared creation time as part of directory identity. On a filesystem reporting mutable change time there, the first move (or copy staging) could invalidate the root even though the folder was not replaced. Stable file keys (Android device/inode fallback) now distinguish self-mutations from a real replacement. Tested using simulated mutable directory timestamps; personal handset filesystem and gestures not verified.

## 1.2.49
- 1.2.48 reused ZIP/Upload protected-name and path-size checks for manual moves. For example a folder containing ordinary `gradle.properties` was denied with the generic unavailable error. Manual transfer now uses its own workspace-bound path validation and identifies protected, missing, unsafe or changed entries. Import and publication checks remain unchanged.
- Git metadata, the managed signing folder, runtime state and links still cannot be transferred by this interface. No cross-project move, overwrite, verified handset install or guarantee of rollback after a killed process.

## 1.2.48
- Files could be renamed/exported but not moved or copied in batches. Use the new select mode and destination picker. Existing destination entries remain untouched.
- Recovery from an ordinary filesystem error is best effort; an Android force-stop/power loss is not a transaction. Check source and destination before repeating an interrupted transfer. Physical-device UI testing remains open.

## 1.2.47
- Mixed assets previously confused tool admission and the icon: an explicitly selected Android app could fail the build handoff if a Godot file existed; Web could advertise the Godot verifier. The Managed loop now receives the actual lane and Android publication rechecks the workspace.
- Shared Android packaging transport still has one foreground/cloud build coordinator; full persistent per-lane job scheduling and device concurrency testing are separate follow-up work. Game export and Android app auto-repair are not interchangeable.
- Preserve legacy workspaces and verify new jobs before trusting disk artifacts or older cloud build records.

## 1.2.46
- Stampak Actions run #14 at d424ed0 failed at Run unit tests; the signer was skipped. Missing signing settings was a misleading interpretation of a job log. The original raw failure could not be authenticated in this workspace.
- Auto-repair requires an actionable diagnostic, an available, authorized project agent and a real pushed code change. Never change a signer or treat absent diagnostics as permission to edit. Stop on a repeated failure, budget, or an owner-controlled blocker.
- Explicit game APK exports may share the underlying Android packaging tool; they do not inherit the Android application auto-build rule. Full per-lane job ownership extraction is future work.

## 1.2.45
- Stampak could repeatedly stop on a saved final step that combined source consistency review with acknowledging unavailable local Gradle/device testing. The old Kotlin-only title matcher never offered cloud-build recovery. Recognize this final handoff only with earlier saved edits, a real review, a missing compiler, and no unresolved errors or requested runtime test. Keep the saved task, project and selected root.
- GitHub account disconnect or failed authorization no longer rewrites the selected build route. Reconnect/link when requested; choosing a route never publishes or dispatches on its own. A project still needs a valid GitHub connection and a workflow for the exact commit.
- A missing DeepSeek key is separate from verified-build-only continuation. Do not bypass model credentials for new edits. An APK build does not establish device behavior; actual device tests remain open.

## 1.2.44
- Xiaomi-family external APK installer uses ACTION_INSTALL_PACKAGE without a result broadcast. On return, compare the installed package against the exact requested APK, then release the install lease even when the result is unknown/cancelled. Do not treat it as a build failure or infer success.
- Android and APK game: stale build records no longer masquerade as live jobs; Android package identity is refreshed on foreground return. An installed app cannot be called the latest without a verified matching local APK. Physical Android installer, package visibility and live Actions are not verified.
- Web and web game: switching projects and tabs now uses scoped browser activity and real page-load results; a loaded page does not prove the site or game is fully functional.
- Godot Studio indicates the operation and last headless verdict, not an APK build or gameplay approval. Android rendering/gameplay is not checked here.
- A reconnect can replace the bridge session without replacing the logical task. Durable owned terminal receipts close the correct chat and trigger scoped queue retry. A real in-progress operation still owns its lane.
- The GitHub connection screen uses the Orqen logo. GitHub.com shows the badge registered to the actual OAuth application; this code does not modify GitHub's registration, profile, or existing credentials.

## 1.2.43
- Files-tab pushes previously updated a toast but never tracked the pushed SHA for the Android icon. Both the standard and parallel Files paths now use a separate read-only observer. Tracking requires an Android workspace, a connected GitHub account, and an exact verified SHA on the repository default branch. A skipped or missing workflow is not a successful build.
- The observer does not create workflows, dispatch duplicate runs, change the chosen build method, or lock the agent queue. Handset and live push verification are outstanding.

## 1.2.42
- 1.2.41 was reported crashing at MainViewModel.kt:1029 on Android 16. With Main.immediate, a constructor-time collection read the not-yet-initialized public StateFlow; the trace did not identify a corrupt transcript. Do not quarantine chat data for this crash.
- The next app version gets clean launch/crash counters. This does not remove the recovery screen for a genuine new-version crash loop.


## 1.2.41
- Earlier backups omitted several portable preference stores, installed skills, call history, the durable event ledger and task state. Existing V1 archives can still be opened, but cannot recover data that V1 did not save.
- Full restore requires an empty project list and nonconflicting storage roots; use project-only import to retain current settings and credentials. Android permission grants, hardware-bound secrets and provider sessions that have expired or been revoked must be restored through their normal flows.
- Archive checks and ordinary write-failure rollback are covered by host tests. A real handset install/uninstall round trip and live credential reauthentication are not verified. Multi-file restore is not a guarantee against force-kill/power loss at the apply stage.

## 1.2.40
- Failed local checks previously had no independently visible, enforced corrective plan. Recovery now gates repairs and only closes on actual success from the same operation and target; stalled runs retain a resumable blocked incident instead of reporting an unverified fix.
- The recovery tool gate is for the app's Managed local project operations. Native CLI, browser/MCP, networking, missing approvals, and CI dependencies still use their existing handling. Headless or syntax outcomes do not establish device or gameplay behavior.

## 1.2.39 — Signing transition
- The 1.2.38 direct-release key was not accessible. The replacement signed APK deliberately cannot update a prior differently signed installation. Future versions in this 1.2.39 lineage must reuse the same signing key, not start over. No install-over or handset verification was performed.

## 1.2.39
- ZIP project creation had no repository prompt, and the existing prompt for some new projects depended on the Android Actions toggle. Repository-only setup is opt-in, scoped to the chosen project/root, and separate from build and push.
- A queued command had a single retry window after AI completion even when a cloud build was still busy. Terminal and retryable build paths now release the matching queue without asking the user to restart the app. Handset and live provider behavior remain unverified.
- Mixed file types no longer determine a different toolbar than the selected project's actual workflow. A separate nested build needs its root chosen; no cross-project build, push, or account switching is implied.
- Managed workspace changes no longer depend only on a planning prompt or recognized approval phrasing. Plan-first enforcement does not cover native CLI, browser/MCP and other external tool execution in this release.

## 1.2.38
- Previously uploads created numbered copies even when the intended file was an updated version. The Files picker now offers explicit conflict resolution, revalidates the destination and leaves existing data unchanged on a rejected overwrite. Mismatched file/folder types can be kept separately only.
- A project ZIP with protected entries previously failed as a whole. Safe entries can now be imported after review; archives with no importable files or invalid paths are still rejected. Do not publish/import credentials separately.
- Physical-device document picker, GitHub account switching, large uploads on a handset and install-over were not exercised on this build computer.

## 1.2.37 — Signing transition
- Android cannot update the previous installation using this newly signed APK. Back up existing projects/settings before uninstalling; do not describe this package as an in-place update. Retain the encrypted signing key separately so later releases in this lineage can keep the same certificate. Real handset and live Actions remain unverified.

## 1.2.37 Android build correction
- The first source candidate failed Kotlin compilation because a void return was introduced inside the repository resolver. Move the Android auto-prompt guard to the correct entry point; manual repository resolution continues for all project types.

## 1.2.37 source candidate
- Real edits could miss automatic APK handoff because of prompt classification; game and website contexts inherited Android-only instructions. The Android handoff now requires the selected Android target and verified work. Parallel/off-screen handling retains a scoped Resume action; still one publisher. GitHub account restrictions cannot be cleared by Orqen.

## 1.2.36 source candidate
- The Android toolchain and original signing key were unavailable in this build environment; a Gradle wrapper fetch failed. Full build and handset OAuth / repository operations are unverified. GitHub restrictions still apply per account.

## 1.2.35
- A skipped opening source-audit transition and the Thai phrase ‘ที่ใช้งานจริง’ could strand a Managed plan. Qualifying source-read receipts now allow that transition; unresolved edits/tests stay pending and the stop includes the active step. Live checkpoint/device behavior remains unverified.

## 1.2.34
- ORQEN_MANAGED_BUDGET with reason tokens used to drop a provider reply when lifetime processed tokens crossed the app threshold. That local stop is removed. Provider rate cooldown waits in the current live task; account quota/credits, context size, filesystem/approval requirements, stalls and real process interruption remain separate. An already-paused older task must be resumed once if its checkpoint is available.

## 1.2.33
- The previous folder picker only made chat attachments; it did not upload into a selected project directory. Files now supports direct folder import with duplicate-name suffixes and no replacement. Keep the target project idle while importing; actual Android picker, installation and sustained throughput are unverified.

## 1.2.32
- The Managed 32 MiB archive ceiling and 25 MiB ZIP attachment ceiling blocked large asset packs. Local ZIP input now supports 10 GiB with separate disk and expansion limits; folder attachments avoid a ZIP round trip. Actual device throughput, Android document-picker behavior and the user's game archive remain unverified.

## 1.2.31
- MCP calls were Global-only. Checked HTTPS servers can now be shared with selected existing projects without giving them Global access. Native Claude project CLI, local stdio, handset and live server verification remain out of scope for this change.

## 1.2.30
- Antigravity’s native approval interface was never compatible with the tool gate. Keep it blocked; project chat uses app-mediated Managed tools instead. Physical login, live model JSON behavior, and concurrent/off-screen account parity remain unverified or unavailable. The reviewed MCP route is Global only; no project or local stdio scope is implied.

## 1.2.29
- The old private-read rule asked again for project code search/source excerpts even at explicit maximum. Bounded evidence now uses the existing pinned grant. A verified recovery copy is still required for eligible automatic deletion in scoped file-only work. Android permissions, protected files, risky actions, and GitHub deletion remain guarded.

## 1.2.28
- Picker changes were locked during project work and Resume could reuse the old provider after an explicit new choice. Queue the selection and review compatible handoffs. Physical Android and live provider verification remain open.

## 1.2.27
- Concurrent Files did not expose Git Push. Added a separate destination-reviewed path for standard GitHub HTTPS checkouts. Real Android/GitHub operation and nonstandard Git config remain separate limits.

## 1.2.26
- The old Resume guard compared only the current selection. Resume can now resolve a matching saved destination without editing selection. Notifications are individually owned; shared tools and real Android verification remain separate.

## 1.2.25
- Stop previously marked live turns as cancelled and the resume chip disappeared when a draft could be sent. Save before teardown, show a standalone Resume action, and persist new compatible API-lane work. On-device stop/reopen, live interruption and previous releases without a checkpoint remain separate limits.

## 1.2.24
- Removed the duplicate active-project banner and supplied provider/build details to the existing card. Physical Android layout and live transitions remain unverified.

## 1.2.23
- Creating or importing a new workspace was wrongly gated on all existing project work, and the general/web path replaced shared workspace state directly. Provisioning now has separate storage and admission. Physical Android create/import and authenticated GitHub results are unverified; shared native tools still have their own limits.

## 1.2.22
- A saved explicit Godot verification step could get stuck demanding a generic parser success after a real headless pass. The journal now handles that exact evidence and legacy blocker; unresolved independent checks and actual game/device verification remain separate.

## 1.2.21
- Concurrent project views previously lacked AI Status and shared workspace navigation. A historical failure could also look like pending work. These paths now share navigation and use exact run/plan evidence. Native shared-runtime tools still require an idle lane, and physical-device verification remains open.

## 1.2.20
- Secondary Work chat was text-only and did not expose its workspace files. Restored scoped attachments and the Files browser and added live card evidence. Full workspace mutations/native runtime parity and physical-device verification remain open.

## 1.2.19
- The 96 KiB whole-text cap blocked exact edits to an approximately 191 KB TSX page while reads by range still worked. Exact local edits now have a separate 512 KiB cap for ordinary source. The user’s DropWay workspace and full TSX build were not changed or verified here.

## 1.2.18
- Opening another project during live work previously switched to read-only history and required a separate single-slot launch panel. The Work composer now submits into two bounded extra API lanes. Native CLI, full workspace actions, device verification and provider-specific rate limits remain distinct limitations.

## 1.2.17
- A listening state could precede microphone readiness and a follow-up could wait for missing recognition callbacks. Added bounded recovery and a nonsegmented follow-up path. Exact OEM/phone reproduction and live verification remain open.

## 1.2.16
- Direct project voice work previously fell back to a restricted lane in confirming modes. It now uses the ordinary composer; ambiguous requests remain guarded. Handset and live provider checks are open.

## 1.2.15
- A provider could emit raw tool markup as visible reply text. Assistant presentation and call playback now block it, and direct spoken continuation recognizes more ordinary Thai phrasing. Real handset and provider verification remain open.

## 1.2.14
- New calls previously started without prior call context, and standard standby ended after at most 90 seconds. Added independent opt-ins with recipient isolation and a local extended wake mode. Android speech/audio support and handset acceptance remain open.

## 1.2.13
- 1.2.12 removed redundant review only for same-chat history. Diagnostic receipt reads and continued work still triggered separate gates. Exact-chat diagnostic consent and checkpoint continuation are now implemented; Android and live provider acceptance remain open.

## 1.2.12
- Project calls could show the Global access picker and always review same-chat history despite an explicit project Full grant. Reused the scoped project permission picker and added exact-chat bounded evidence handling. Handset and live provider verification are open.

## 1.2.11
- Minimized standby could appear to fail due to missing language even when Android recognition had temporarily stopped. The implementation now distinguishes errors and attempts bounded recovery. Exact handset cause and behavior remain unverified. Antigravity account tools are not implemented.

## 1.2.10
- Added user-defined wake phrases and shorter, quieter speech detection for speaker interruptions with echo and partial-transcript guards. Handset mic/echo/latency and device-specific fallback behavior are still unverified.

## 1.2.9
- Antigravity could report a failed login when model discovery was unavailable after code submission. On compatible CLIs the app now checks official login status first, offers status-only recovery, and reports model-list failure separately. The exact Google/account error on the user's handset remains unverified.

## 1.2.8
- Git clones reused Quick Chat random labels. New clones use the repository name with separate project IDs and workspace labels. Existing names/files are untouched; older picker clones with recorded GitHub metadata remain searchable by their repo alias. Handset and live account verification remain open.

## 1.2.7
- Global Chat and Call previously used separate model overrides and a provider list tied to the default engine. They share the selected Global provider/model now. Live account and Android audio remain open; native account channels are intentionally conversation-only.

## 1.2.6

- Project AI call previously requested separate permission and omitted live scoped work from the normal chat. Runtime policy and exact owned chat updates have been connected. Physical-device, live-provider, shell/build and native CLI limits remain as documented.

## 1.2.5

- Replaced fixed floating workspace shortcuts that overlapped project cards. Dropdown positioning, accessibility and live call re-entry still need handset verification.

## 1.2.4

- Workspace failures no longer make the entire project card red. Warning remains in a compact task status. Check appearance and interaction on a physical handset.

## 1.2.3

- Fixed: selecting Android on ZIP import could show a Game icon because Godot detection took priority. Test coverage includes persisting/reopening the Android category with competing markers. Physical rendering and taps still need a handset.
## 1.2.2
- Mixed ZIPs require an explicit project category; marker detection cannot promise that an imported project builds.
- Linking on a physical device and authenticating against a live GitHub account are open handset checks. No automatic replacement of a different Git destination or reconciliation of differing histories.

## 1.2.1

- A successful Antigravity selection does not enable native project-editing tools: the external runtime approval check still blocks those operations. Android and live accounts still need the handset acceptance check.

## 1.2.0 — Global speaker interruption physical testing
- Android 13+ with compatible echo cancellation and on-device audio-source recognition is needed for the speaker path. Native behavior can vary by phone/speech engine. Use the existing manual Interrupt control if unsupported. Echo and natural Thai interruption require a real handset check.

## 1.1.100 — Antigravity sign-in

- 1.1.99 could wait indefinitely for a terminal menu before obtaining a sign-in URL. 1.1.100 uses the officially supported direct command on the updated CLI. The real ARM64 CLI produced a Google URL locally; Android/PRoot and completing login on a real account are not yet verified.

## 1.1.99 — สิ่งที่ยังต้องยืนยัน

- ยังต้องทดสอบตำแหน่งและการลากปุ่มผ่านหน้าต่างจริง, เสียงลำโพง, wake-by-name, audio focus, ปุ่มไมค์และคีย์บอร์ดบน Android จริง.
- การเรียกชื่อใช้ในช่วงรอฟังของสาย Global ที่ยังเปิดอยู่ใน Orqen เท่านั้น ไม่ใช่ wake word นอกแอปหรือหลังปิดไมค์. เครื่องที่ปิดไมค์/ไม่รองรับ recognition ต้องใช้ปุ่มไมค์เมื่อมีสิทธิ์.

## 1.1.98 — สิ่งที่ยังต้องยืนยัน

- ต้องยืนยัน Google OAuth, การเปิดเบราว์เซอร์จริง, CLI model entitlement และการคงสถานะหลังเปิดใหม่ด้วยบัญชี/มือถือที่อนุญาต. รองรับ flow แบบ manual code ที่ agy รองรับ ไม่จำลอง callback ของ CLI เวอร์ชันอื่น.
- Settings Registry เปิดเฉพาะรายการที่ผูกระบบจริง; การตั้งค่าบัญชี ผู้ให้บริการ สิทธิ์ การถอนติดตั้ง/ลบข้อมูล และค่าระดับโปรเจกต์ไม่กลายเป็นคำสั่งเขียนผ่าน Global settings registry. สีพื้นหลัง/ข้อความแบบกำหนดอิสระ, density, animation และ dynamic color ยังไม่ได้เพิ่ม.
- Batch ไม่ใช่ transaction ข้าม repository; รายงานผลรายรายการและใช้ Undo สำหรับรายการที่ตรวจสอบแล้ว. การคงสายขณะเปลี่ยนธีมและความเร็วเสียงต้องตรวจบน Android จริง.

## 1.1.97 — ข้อจำกัด

- ช่อง Managed รองรับสองโปรเจกต์ที่เข้าเงื่อนไข ไม่ใช่หลาย Native Runtime; การเข้าคิวรองรับเส้นทางเดิมที่เข้าเงื่อนไข ไม่รับประกันหลัง Force Stop.
- ยังไม่ทดสอบสายลอย เสียง UI และงานพร้อมกันบนมือถือหรือ Provider จริง. ดู [ขอบเขต](PROJECT_PROVIDERS_1_1_97.md).

## 1.1.96 — ข้อจำกัดปัจจุบัน

- ยังไม่มี OS sandbox สำหรับ Project shell/build/Godot หรือ arbitrary MCP/Skills. JSON syntax ไม่ใช่ test/build.
- Git รองรับเฉพาะรูปแบบและขนาดที่กำหนด; คิวไม่ได้ทำงานหลัง Force Stop และไม่ replay งานกำกวม.
- ไม่ได้ยืนยัน Android จริงและ Apexie จริง; ยังไม่มี Calendar update/delete, Reminder/SAF และ Browser/MCP เต็มรูปแบบ. ดู [ขอบเขต](SCOPED_EXECUTION_1_1_96.md).

## 1.1.95 — ขอบเขตที่ยังไม่ผ่าน acceptance

- ไม่มีผลยืนยันบน Android จริงหรือ Apexie จริง. ไม่เปิด shell ให้ Project Call เพราะขอบเขตแบบ OS sandbox ยังไม่มี.
- Git รองรับ loose objects เปรียบเทียบไฟล์กับ HEAD เท่านั้น; งาน legacy ไม่ resume นอกจอ. ปฏิทินอ่านเฉพาะช่วงเวลาติดนัด; ไม่เขียนนัดหรือสร้างการเตือนเอง.
- Browser, MCP และ Skills ยังไม่รองรับเครื่องมือภายนอกโดยพลการ; ดู [รายงานขอบเขต](FOLLOW_THROUGH_1_1_95.md).


## 1.1.94 — สิ่งที่ยังต้องยืนยันและขอบเขต

- ช่องทาง Project Call จำกัดเครื่องมือด้านไฟล์ จึงไม่รันเทสต์หรือบิลด์อัตโนมัติ และไม่ได้อ้างว่าเป็น sandbox สำหรับ shell.
- ยังไม่มีผลบน Android จริงหรือการวัด Apexie จริง; การอ่านไฟล์จะปฏิเสธเมื่อระบบไฟล์ไม่รองรับการตรวจ revision ที่กำหนด.
- ไม่เริ่มงานซ้ำเมื่อไม่ทราบผลการรับคิวเดิม และยังไม่รวม resume แบบเบื้องหลังหรือการอัตโนมัติเบราว์เซอร์และ MCP เต็มรูปแบบ. ดู SCOPED_ASSISTANT_1_1_94.md.

## 1.1.93 — สิ่งที่ยังต้องยืนยัน

- ยังไม่มีผลตรงจาก Apexie หรือเสียงและ UI บนโทรศัพท์จริง. ไม่อ้างตัวเลขประหยัด.
- การตรวจเบราว์เซอร์จากผู้ช่วยเป็นการอ่านสถิติแบบอนุมัติ ไม่เปิดหรือคลิกแท็บแทนผู้ใช้. MCP tools/call ทั่วไปและ resume แชทเบื้องหลังไม่ได้เพิ่มในรุ่นนี้.
- ดูขั้นทดลองเสียงเปิดไมค์ซ้ำและการโทรศัพท์จริงใน [รายงานรุ่น](INTEGRATION_1_1_93.md).

## 1.1.92 — ข้อจำกัดการตรวจ

- ไม่มีผลเปรียบเทียบต้นทุนจากบัญชี Apexie จริง จึงไม่อ้างว่าประหยัด 30–50% หรือเลือก Stable Catalog จากการคาดเดา
- สายเสียงและ UI ยังไม่มีผลทดสอบ Android จริง คลื่นขณะพูดเป็นสถานะเมื่อ TTS ไม่ให้ข้อมูลแอมพลิจูด
- ผู้ช่วย structured tools ยังไม่ครอบคลุมทุกการตั้งค่า เว็บไซต์ที่ล็อกอิน MCP/Skill แบบครบวงจร หรือการ resume ข้ามโปรเจกต์ ดู [ขอบเขตระบบ](ADAPTIVE_UPGRADE.md)

## Custom ดึงโมเดลและผลตรวจไม่ชัด / โหมดลำโพงอาจเงียบ · 1.1.91

- 1.1.90 แสดงคำเตือนกว้าง ๆ สำหรับผลตรวจ Custom และวาง Model ID ก่อนคีย์. 1.1.91 ให้เสร็จจากช่อง URL/คีย์ก่อนดึง GET รายชื่ออัตโนมัติ; แตะเลือกโมเดลเพื่อค้นหา. ถ้ารายการมีโมเดลเดียวและยังไม่ได้เลือก จะเลือกให้; เซิร์ฟเวอร์ที่ไม่มี endpoint รายการยังกรอก Model ID ได้. ไม่ยิงคำสั่งสร้างคำตอบอัตโนมัติ.
- รองรับ URL ฐานหรือ URL เต็มที่ลงท้ายด้วย /chat/completions, /responses, /messages, /models; รักษา path ก่อนหน้านั้นและ port. แสดง Base URL ที่จะใช้ ไม่ยอมรับคีย์ที่ฝังไว้ใน URL และไม่เดา path เพิ่ม/ไม่ตาม redirect พร้อมคีย์. Apexie ใช้ Base URL /v1 และ OpenAI Chat ตามคู่มือผู้ให้บริการ. ไม่ได้ตรวจด้วยบัญชี Apexie จริง.
- รุ่น 1.1.85 ใช้ Android TTS ด้วยค่าช่องเสียงเดิม ไม่เข้าหรือรอโหมดสื่อสาร. ผู้ใช้รายงานว่ารุ่นนั้นเล่นผ่านลำโพงได้ แต่รุ่นใหม่ไม่เหมือนเดิม. คืนทางเล่นเสียงนี้ในโหมดลำโพง (ตามเส้นทางเสียงสื่อของเครื่อง รวมถึงหูฟังถ้า Android เลือกอยู่); โหมดแนบหูยังแยกและไม่เปลี่ยนไปเปิดเสียงดังโดยเงียบ ๆ. การพูดรับก่อนตรวจ ประวัติสาย การอ่านเวลา และการทำงานต่อยังอยู่. ยังต้องลองลำโพงมือถือจริง.
- ในแท็บประวัติการโทร เลือกลบสายที่จบแล้วหรือล้างรายการหลังยืนยันได้ ไม่ลบข้อความแชทผู้ช่วย แชทโปรเจกต์ หรือสายที่กำลังคุย.
- ทดสอบบนเครื่อง: กรอก URL และคีย์ ออกจากช่อง → รายการขึ้น → เปิดค้นหา → เลือกโมเดล → ทดสอบการตอบ → บันทึก. ลองสลับผู้ให้บริการแล้วตรวจว่าไม่ติดคีย์หรือรายชื่อเก่า; เปิดสายโหมดลำโพงเทียบ 1.1.85 และทดสอบแนบหูแยก.

## ขอบเขตคำสั่งผู้ช่วยระดับแอป · 1.1.91

- จากผู้ช่วยหลัก พิมพ์ “ส่งให้โปรเจกต์ ชื่อโปรเจกต์: งานที่ต้องการ” หรืออ้างเลขจากรายการล่าสุด ระบบใช้ชื่อที่ตรงกันและแชทของโปรเจกต์นั้นผ่าน Agent เดิม; คำสั่งเสียงต้องเรียกออแคนก่อน. ชื่อไม่ชัด ชื่อซ้ำ หรืองานเดิมปิดกั้น จะไม่ส่งไปโปรเจกต์อื่น. ไม่ข้ามการอนุมัติของโปรเจกต์.
- เพิ่มการเช็กสเปกจาก Android จริงโดยไม่อ่านตัวระบุส่วนตัว, การนับประวัติสายแยกผู้ช่วย/โปรเจกต์, ตรวจสถานะสกิลติดตั้งและสถานะ MCP ที่บันทึก, ทดสอบ MCP ระยะไกลตามชื่อด้วยตัวตรวจเดิม ไม่เรียกใช้เครื่องมือ MCP. ถ้า MCP รัน local executable ให้เปิดหน้ายืนยันใน MCP. สกิลยังยืนยันแหล่งที่มาก่อนติดตั้ง.
- ตั้งธีมมืด/สว่าง/ตามระบบได้ด้วยคำสั่งตรง. เมื่อขอปรับให้เหมาะกับเครื่อง จะดู RAM และปรับเฉพาะเปิดการย่อบริบทถ้าปิด ไม่เปลี่ยนโมเดล คีย์ โควตา สิทธิ์และไม่ลบโปรเจกต์หรือข้อมูลเอง. ไม่ใช่สิทธิ์ควบคุมการตั้งค่าทุกช่องหรือโทรศัพท์ทั้งเครื่อง.

## Custom เคยแชร์คีย์ข้ามปลายทาง · 1.1.90

- รุ่นเก่าเก็บ Custom เป็นชนิดเดียวและใช้คีย์กองเดียว. รุ่นนี้ย้ายเฉพาะ URL/โมเดล/เอนจินเดิมเป็นรายการแยก คีย์กองเดิมไม่ได้คัดไปให้โปรไฟล์ใด; ใส่คีย์แต่ละเจ้าจากการตั้งค่าของเจ้านั้นอีกครั้ง. Swarms ที่เคยเลือก Custom แบบรวมต้องเลือกชื่อโปรไฟล์ใหม่.
- โปรไฟล์แม้ใช้ URL เดียวกันไม่แชร์คีย์. ถ้าเปลี่ยน URL คีย์และเฮดเดอร์เก่าไม่ถูกส่งไปปลายทางใหม่ และถูกลบหลังบันทึกสำเร็จ. เก็บ API key/เฮดเดอร์ด้วย Keystore แยกจากค่าทั่วไป; อย่าใส่คีย์ใน URL. การลบโปรไฟล์ลบเฉพาะข้อมูลและคีย์ของโปรไฟล์นั้น ไม่เลือก Custom รายอื่นให้เอง.
- ทดสอบบนมือถือด้วยคีย์ที่ตั้งใจใช้กับผู้ให้บริการสองรายจริง: เพิ่ม A/B → สลับเลือกใช้และทดสอบ → ลบ B → A ยังใช้ได้ → เปลี่ยน URL ของ A แล้วตรวจช่องคีย์. แหล่งข้อมูลหรือปลายทางจริงไม่ได้ทดสอบใน Workspace.

## เสียงตอบขึ้นช่องแนบหูชั่วคราวและเช็กงานแล้วเงียบ · 1.1.90

- รองรับคำขอชื่อของแต่ละโปรเจกต์จากทะเบียนจริง และคำถามเวลา/วันที่จากนาฬิกาและเขตเวลาของโทรศัพท์. ไม่ขยายสิทธิ์ไปอ่านข้อมูลส่วนตัวของแอปอื่น.
- เมื่อต้องตรวจ เปิดไฟล์ หรือมอบหมายงาน สายพยายามพูดรับสั้น ๆ ก่อนเริ่มและแสดงสถานะกำลังตรวจ; หากไม่ได้ยินเสียงรับเพราะ TTS/ช่องเสียงไม่พร้อม จะยังเริ่มตรวจและให้ดูข้อความได้.
- ฝั่งเสียงสนทนาเปิด AudioTrack เงียบในหน่วยความจำเพื่อให้ระบบตั้งช่องเสียงก่อน; ยืนยันชนิดช่องเสียงที่วัดได้และความนิ่งก่อนเล่นคำตอบ. หากยืนยันไม่ได้ ไม่ปล่อยคำแรกไปช่องอื่นและกลับมารับฟังได้. ไม่เปลี่ยนระดับเสียงเครื่อง. ต้องลองลำโพง/แนบหูและระยะเริ่มคำแรกจริงบนมือถือก่อนยืนยันผล.

## ช่องเสียงและผู้ช่วยทั้งแอป · 1.1.89

- 1.1.88 ตั้งลักษณะเสียงเป็นการสนทนา แต่ไม่เลือกช่องสื่อสารให้ชัด จึงออกช่องแนบหูบนอุปกรณ์ที่ผู้ใช้รายงาน. 1.1.89 ขอช่องลำโพงเครื่องเป็นค่าเริ่มต้น รองรับแนบหูเมื่ออุปกรณ์มีช่องนั้น และบันทึกค่าที่สลับสำเร็จ. วางสายคืนช่องเสียง/โหมด; ไม่ยึดโหมดของแอปโทรศัพท์หรือสายที่กำลังใช้งาน. ยังต้องทดสอบ AEC, ลำโพงและแนบหูบนเครื่องจริง. “ออแคน” รองรับเป็นคำเรียกในเครื่อง แต่การตัดเสียงขณะ TTS ขึ้นกับความสามารถอุปกรณ์ ไม่ใช่การรู้จำผู้พูดจากเสียง.
- คำถามภาษาไทยเกี่ยวกับจำนวนโปรเจกต์และคำขอดูโปรเจกต์ในแอปอ่านทะเบียนจริง ไม่ใช้โมเดลนับหรือเดา. ติดตามบริบทคำถามจำนวนเมื่อผู้ใช้ชี้แจงว่าเป็นแอปนี้. รายการแบ่งหน้า 8 ชื่อ เลขผูกกับ snapshot และใช้ “รายการถัดไป”; รองรับทั้งสายที่เริ่มจากหน้าโปรเจกต์และแชทผู้ช่วย.
- ผู้ช่วยหลักเป็นหน้าเต็ม แยกประวัติจากแชทโปรเจกต์. รองรับคำสั่งที่ระบุชัดผ่านแอป ไม่เปิดให้โมเดลเขียนค่าตามใจ. คำสั่ง “ตั้งค่าแอปให้เหมาะสม” เปิด auto-compaction ค่าเริ่มต้นเท่านั้น หากเปิดอยู่แล้วไม่เปลี่ยน; ไม่เปลี่ยน token limit, โมเดล, การอนุมัติ, แหล่งเชื่อมต่อ หรือคีย์. สกิลที่รู้จักใช้ตัวจัดการติดตั้งเดิมหลังผู้ใช้เห็นแหล่งที่มาและยืนยัน; สกิลอื่นไปหน้าค้นหา. GitHub MCP เปิดแบบฟอร์มที่เตรียมปลายทาง ไม่ได้เชื่อมหรือส่งคีย์เอง; ตัวอื่นใช้หน้ากรอก/นำเข้าเดิม.
- ทดสอบบนมือถือ: โทรแล้วสลับลำโพง/แนบหูขณะฟัง ตัดสายแล้วเช็กเสียงแอปอื่น, เรียก “ออแคน” ระหว่างเสียงตอบ, ถามจำนวนเทียบกับหน้าโปรเจกต์, ยกเลิกหน้าติดตั้งสกิลต้องไม่เกิดงาน และเปิด MCP ต้องไม่เชื่อมก่อนผู้ใช้บันทึกหรือทดสอบ.

## สายหลัก พูดแทรก และพื้นที่เข้าถึงบน Android · 1.1.88

- ปุ่มโทร/แชทผู้ช่วยบนหน้าโปรเจกต์ทำงานได้โดยไม่ต้องเปิดโปรเจกต์ก่อน. พูดหรือลองพิมพ์ “ขอรายการโปรเจกต์”, “ออร์เคน เลือกโปรเจกต์ที่หนึ่ง”, “สรุปโปรเจกต์ที่หนึ่งให้ฟัง”, “ออร์เคน ช่วยแก้สีปุ่มในโปรเจกต์”. หมายเลขผูกกับรายการที่แสดงล่าสุดไม่ใช่ลำดับที่เปลี่ยนระหว่างงาน; รายการเสียงแสดงสูงสุด 8 ชื่อและโปรเจกต์อื่นเลือกด้วยชื่อเต็ม. โปรเจกต์ที่ชื่อซ้ำหรือขัดกับงานที่เลือกไม่ถูกสั่งโดยเดา.
- คุยธรรมดาและประวัติสายยังแยกจากงาน. คำเรียก “ออร์เคน” เป็นสัญญาณเริ่มสั่งงาน/เปลี่ยนโปรเจกต์/หยุดงาน ไม่ใช่ระบบยืนยันเจ้าของเสียง. ระหว่างหน้าต่างสนทนาที่เปิดอยู่ยังอาจได้ยินเสียงคนรอบข้าง. เมื่อเงียบจะพักสายโดยยังฟังคำเรียกในเครื่อง; เมื่อล็อกจอหรือระบบหยุดบริการ พฤติกรรมขึ้นกับ Android/OEM. หลังวางสายไม่ฟังต่อ.
- ใช้ Android SpeechRecognizer ในเครื่อง; ขอ segmented session บน Android 13+ และล้มกลับไปรับทีละช่วงเมื่อเครื่องไม่รองรับ. เป็นคำขอให้รับเสียงนานขึ้น ไม่รับประกันเวลาจริงของระบบถอดเสียง. แจ้งเตือนรูปโทรเป็นตัวสำรองเสมอ; ตำแหน่ง Live Update เป็นสิ่งที่ Android เลือก ไม่สามารถบังคับไว้ข้างรูกล้อง.
- การพูดแทรกขณะเสียงตอบใช้ AEC และการตรวจพลังงานแบบไม่เก็บ PCM. ถ้าไม่มี AEC หรือแพลตฟอร์มเปิดไมค์ซ้อนช่วงเสียงตอบไม่ได้ ใช้คำสั่งหลังเสียงตอบหรือปุ่มเดิมได้. ยังไม่ได้ยืนยัน Bluetooth, speakerphone, การแจ้งเตือน และภาษาไทยบนมือถือจริง.
- ไม่เพิ่มสิทธิ์อ่านทั้งเครื่อง, Accessibility, รูท หรือการอ่านข้อความจากแอปอื่น. เลือกไฟล์ข้อความ/JSON ผ่าน Android แล้วใช้ “ค้นในไฟล์ คำค้น”; ค้นส่วนสูงสุด 65,536 อักขระ/3,000 บรรทัดในเครื่อง. ผู้ให้บริการข้อความที่เลือกยังมีโควตาตามเดิม.

## ประวัติส่วนตัวและการมอบหมายจากสาย · 1.1.87

- ตัวแอปเก็บข้อความที่ถอดได้และคำตอบในประวัติสายบนเครื่อง (ไม่บันทึกเสียง ไม่รวมในสำรองข้อมูล Android ไม่แชร์บทสนทนาเป็นแชทงาน) แยกตามโปรเจกต์และแชท; ลบประวัติส่วนนี้เมื่อลบแชทต้นทาง.
- แชทหลักรับเฉพาะงานที่ระบุชัด แสดงป้ายมอบหมาย และใช้ Agent/สิทธิ์/ขั้นตอนปกติ. หากอยู่คนละแชท จะไม่ส่งงานหรือย้ายสิทธิ์เอง. ไฟล์ที่ยังเป็นร่างไม่ถูกส่ง. รูปอ้างถึงใช้รูปที่แนบและส่งล่าสุดในแชทต้นทาง ต้องใช้โมเดลที่รับรูปได้. ไฟล์ชนิดอื่นที่อ้างถึงเป็นบริบทให้เครื่องมือโปรเจกต์เดิม.
- การสนทนาและการมองรูปใช้ API ที่กำหนดไว้ ไม่ได้รองรับ Claude Login โดยตรง; คำสั่งทำงานผ่าน Agent เดิม. โควตาโมเดลยังคิดตามผู้ให้บริการ. ระบบเสียงเป็นสลับกันพูด และข้อจำกัดของ Android/OEM ยังใช้ตามเดิม. ต้องทดสอบสายจริง การถอดเสียงไทย ชุดเสียงออฟไลน์ การสลับแอป และการเริ่ม/ทำงานต่อเมื่อปิดหน้าจอ.
- ทดสอบด้วยมือ: คุยเรื่องทั่วไปแล้วเช็กว่าแชทหลักไม่เพิ่มข้อความ; วางสายแล้วเปิดประวัติ; ส่งรูปไปแชทหลักจากนั้นในสายถาม “ช่วยดูรูปที่ส่ง”; สั่ง “ช่วยแก้สีปุ่มในโปรเจกต์เป็นสีเขียว” แล้วเช็กไฟล์จริงกับสถานะในแชท; ทดสอบแชทอื่นว่าไม่ได้รับคำสั่ง.

## สายเสียง Orqen แบบสลับพูด · 1.1.86

เริ่มสายจากปุ่มโทรในแชทที่มองเห็น ใช้สิทธิ์ไมค์และแจ้งเตือน; ผูกกับแชทเดิมแม้เปลี่ยนหน้า. Android 12+ และระบบถอดเสียง/ชุดเสียงออฟไลน์ของเครื่องเป็นข้อกำหนด. สั่งพูดแทรกจากหน้าสายหรือแจ้งเตือน เสียงไม่ฟังทับกับการพูดกลับ ไม่ใช่ full-duplex. ส่งข้อความและช่วงท้ายของแชทที่ยินยอมให้ผู้ให้บริการโมเดลเพื่ออธิบาย ไม่ได้สั่งแก้ไฟล์จากสาย (ยังใช้ไมค์พิมพ์เดิมได้). ไม่มีการใช้ PSTN, ไม่มีไฟล์บันทึกเสียง, ไม่เก็บบทสนทนาสายในตัวแอป, จบไม่เกิน 15 นาทีหรือ 16 คำขอ. ยังไม่ยืนยันพฤติกรรมจริงเมื่อสลับแอป/ล็อกจอบนมือถือ.

## สั่งงานและฟังคำตอบด้วยเสียง · 1.1.85

ใช้ SpeechRecognizer ของ Android หลังผู้ใช้เริ่มหนึ่งช่วงและอนุญาตไมค์; โหมดในเครื่องมีเมื่อระบบรองรับ ถ้าเลือกบริการ Android เอง บริการอาจถอดเสียงออนไลน์. ส่งเฉพาะผลสุดท้ายและไม่รวบข้อความร่าง/ไฟล์แนบไปอัตโนมัติ. อ่านคำตอบด้วยเสียงที่เครื่องระบุว่าออฟไลน์และติดตั้งแล้ว ไม่มีการสลับไปเสียงออนไลน์. หยุดรับหรือเล่นเสียงเมื่อออกจากแชท/แอป. ไม่มีการโทรต่อเนื่อง ไม่มีการเก็บไฟล์เสียงหรือฝึกโมเดลจากเสียง. ภาษาไทยและชุดเสียงจริงขึ้นกับอุปกรณ์; รอยืนยันบนมือถือจริง.

## เพดานสะสมถูกเข้าใจว่า Context เต็ม · 1.1.84

เดิมงบ Managed ตั้งตายตัว 8M ต่อการรัน และข้อความหยุดเรียกว่าเพดานของโมเดล. รุ่นนี้คงค่าเดิม 8M แต่ตั้ง 2M/8M/16M ในแชทได้ระหว่างทำงาน ไม่รีเซ็ตยอดที่ใช้แล้ว. Context ยังเป็นงบต่อคำขอและถูกจำกัดตามโมเดล; คำขอที่ส่งแล้วเปลี่ยนย้อนหลังไม่ได้. ถ้าเปิดย่ออัตโนมัติ แอปพยายามลดผลเครื่องมือเก่าก่อนถึงเพดานโดยรักษาคำสั่งเดิมและคู่ล่าสุด. เพดานนี้ไม่ใช่ค่าใช้จ่ายจริงหรือโควตาบัญชี และไม่ปลดล็อกข้อจำกัดจากผู้ให้บริการ.

## สร้างโมดูลแล้วแต่ยังไม่ได้เชื่อม ถูกตีว่าเป็นข้อจำกัดจริง · 1.1.83

ก่อนแก้ เอเจนต์ปิดรอบด้วยสถานะ blocked แม้สาเหตุมีเพียงงานคงเหลือ. รุ่นนี้เปิดขั้นเดิมด้วยงบกู้คืนที่จำกัดและให้ลงมือทำส่วนย่อยที่ทดสอบได้ ไม่ย้อนขั้นที่ปิดแล้ว ไม่เพิ่มสิทธิ์หรือกลืนข้อจำกัดภายนอก. ขั้นที่กลับมาทำต้องมีผลการแก้และหลักฐานตามเดิม; Headless เพียงอย่างเดียวห้ามปิดงานฟีเจอร์ที่ยังไม่ครบ. รอยืนยันบนมือถือกับผู้ให้บริการจริง.

## ขั้นตรวจ Headless ผ่าน แต่ยังติดเพราะยังไม่ลองเล่น · 1.1.82

ชื่อขั้นภาษาไทยที่ขึ้นต้นด้วยการเรียกตัวตรวจไม่เข้าตัวจำแนกครบทุกกรณี และเอเจนต์อาจรายงานข้อจำกัดเรื่อง gameplay/หน้าจอเป็น blocker แม้ขั้นกำหนดเพียง Headless. รุ่นนี้ยอมรับผลผ่านแบบ typed ในขั้นที่ขอ Headless เท่านั้น; ถ้าขอการเล่นจริง/Android ไว้โดยตรง หรือผลตรวจยังไม่ผ่าน จะไม่ปิดขั้นแทน. ขั้นสุดท้ายที่มีเพียงการสรุปจบด้วยข้อความรายงานจริง ไม่ใช้การอ่านไฟล์เทียมและไม่ข้ามขั้นก่อนหน้า. รอยืนยันบนมือถือจริง.

## งาน Managed อ่านวนก่อนปิดขั้นตรวจผล · 1.1.81

**ก่อนแก้:** guard ไม่มีความคืบหน้าหยุดงาน แม้ยังมีผลล้มเหลวที่นำไปแก้เฉพาะจุดได้หรือ Godot มีหลักฐานพร้อมปิดขั้นแล้ว. **หลังแก้:** ลองกู้แบบจำกัดครั้งจาก checkpoint เดิม โดยเก็บผลตรวจและอนุญาตให้ทำเฉพาะงานที่สอดคล้องกับแผน. ไม่เปิดสิทธิ์เพิ่ม ไม่สร้างงานใหม่ ไม่ปิด validation และไม่รับรองว่าข้อจำกัดของบัญชีหรือบริการภายนอกแก้ได้อัตโนมัติ. รอยืนยันบนมือถือกับผู้ให้บริการจริง.

## ORQ-01 · แก้เคสเพิ่มใน 1.1.80 · รอยืนยันบนมือถือ

**เคสใหม่บน 1.1.79:** ขั้นที่ 4 ชื่อปรับกล้อง/การเดิน/การเข้าตี มีข้อกำหนด syntax ค้าง แต่ไม่ได้ชื่อว่า Godot จึงไม่รับผล Headless แยกจากการพบ parse error จริงในไฟล์สคริปต์ของเกม การพบไฟล์ฉากหรือข้อความ tool completed ไม่ใช่ผลทดสอบผ่าน

**การแก้ใน 1.1.80:** ผูกรายการตรวจในแผนกับไฟล์ `.gd/.tscn` ในรากเกมเดียวกัน ย้ายรายการผิดประเภทใน checkpoint เก่าเฉพาะ hash ที่ตรงกับไฟล์ Godot จริง; ผลผ่านต้องมาจากตัวตรวจแบบ typed ไม่ใช่ข้อความเอเจนต์ ผลทดสอบก่อนหน้าใช้ต่อได้ในงานเดียวกันเมื่อคำนวณ hash แล้วตรงกันเท่านั้น การแก้ไฟล์ในชุดทดสอบทำให้ต้องตรวจใหม่ ไม่ข้ามข้อกำหนด Python/JSON, gameplay, rendering หรือ APK; ไม่แก้สคริปต์ของเกมผู้ใช้ในตัว APK นี้

**ทดสอบบนมือถือ:** อัปเดตแอปโดยไม่ล้างข้อมูล แล้วกดทำต่อในแชทเดิม ตรวจว่าเมื่อไฟล์ปัจจุบันผ่าน Godot ขั้นที่ค้างปิดได้ และหากมี parse error จริงให้ AI แก้ตามตำแหน่งก่อนตรวจซ้ำ.

**อาการใน 1.1.70 บน Android:** ผู้ใช้ทดลองเล่นได้, กด Headless ผ่าน, จากนั้นงานเดิมรายงานว่า `verify_godot` ผ่านด้วย Godot 4.7.2 (import + 120 เฟรม) แต่ขั้นที่ 6 ติดขัดและจบด้วย `ORQEN_MANAGED_PLAN_INCOMPLETE` แผนยังเรียกหลักฐาน `syntax_check` ทั้งที่เครื่องมือ `check_syntax` ไม่รองรับ GDScript. ตรวจพบในซอร์สว่า journal ผูกการรับหลักฐานกับคำว่า headless/smoke test เท่านั้น ชื่อขั้นภาษาไทยที่ใช้จริงจึงไม่เข้ากฎ และข้อกำหนดเช็ก syntax ไม่ถูกแทนด้วยผล Godot

**สิ่งที่ตรวจและเกณฑ์กันบั๊กซ้ำ**

1. ตรวจ `ManagedWorkPlan`, `ManagedWorkJournal`, `ManagedDshSession`, `ManagedGodotVerification` และ Completion Gate; ไล่ทั้งแผนใหม่และแผนเก่าที่กดทำต่อ
2. ให้ผลผ่านแบบมีหลักฐานจาก Godot จริงและตรงกับชุดไฟล์/รากโปรเจกต์นั้น ใช้ปิดขั้นตรวจ Godot ที่เกี่ยวข้องได้ โดยไม่เรียก `check_syntax` กับ `.gd` ที่เครื่องมือไม่รองรับ
3. อย่านับ `verify_godot completed`, ผล static, ผลล้มเหลว หรือผลจากเกม/ไฟล์คนละชุดว่าเป็นหลักฐานผ่าน หากแก้ไฟล์ที่เกี่ยวข้องทีหลังต้องตรวจใหม่ ไม่ใช้ผลเดิมแทนการทดสอบเล่น, APK หรือการตรวจไฟล์ภาษาอื่น
4. เพิ่ม regression test: เปิดงานเก่าที่ติดเงื่อนไขเดิมแล้วปิดขั้นได้เมื่อมีผลผ่านจริง; ผลไม่ผ่าน/ไม่ตรงชุดต้องยังค้าง; งานที่มีการตรวจคนละประเภทต้องไม่ได้รับการยกเว้น

**วิธียืนยันบนมือถือ:** อัปเดต APK 1.1.71 แล้วกดทำต่อในแชตเดิม เมื่อ Godot ยืนยันไฟล์ปัจจุบัน ขั้นตรวจจึงปิดได้ ไม่ใช้ข้อความผ่านเก่าหรือผล static หากยังค้าง ให้เก็บชื่อขั้นและคำวินิจฉัยล่าสุด ไม่แก้ไฟล์เพื่อฝืนปิดแผน

**เคสล่าสุดที่ 1.1.74 แก้:** ขั้นที่ 6 ชื่อ `ตรวจสอบโปรเจกต์ด้วย verify_godot` ไม่เข้ากฎเดิมเพราะ underscore เป็นส่วนหนึ่งของคำ จึงค้างที่ syntax check แม้ผล headless 120 เฟรมที่ผู้ใช้รายงานจะผ่านแล้ว. ปรับชื่อเครื่องมือตรงตัวเป็นชื่อการตรวจในตัวจำแนกก่อนจับคู่. เมื่อกดทำต่อในแผนเดิม ต่อให้ไม่มีไฟล์แก้ใหม่ ระบบตรวจไฟล์ปัจจุบันได้เมื่อขั้นถัดไปต้องการ Godot เท่านั้น. ต้องได้หลักฐานจริงและตรงรากเกมจึงปิดขั้น ไม่ใช้ข้อความเก่า ไม่แทน APK, UI หรือการเล่นจริง.

อีกบั๊กในรายงานเดียวกัน: ก่อนหน้านี้ระบบนับโควตาตรวจตั้งแต่ก่อนขออนุมัติ เมื่อปฏิเสธแล้วจะขึ้นเหมือนตรวจไฟล์ชุดนี้ไปแล้ว. ตอนนี้นับเมื่อได้รับสิทธิ์และกำลังจะเริ่มตรวจ แยกเหตุปฏิเสธ/รอจนหมดเวลา และไม่ถามซ้ำในงานรอบเดิม. ถ้าต้องการตรวจในงานถัดไปใช้การอนุมัติแยกตามเดิม.

## ORQ-02 · แก้แล้วใน 1.1.70 · Linux runtime ขาด Fontconfig

ก่อนแก้: กดเล่น/Headless แล้ว Godot เปิดตัวได้ แต่ขึ้น `libfontconfig.so.1: cannot open shared object file` และตัวตรวจแสดงข้อผิดพลาดกว้าง ๆ. หลังแก้: ใน 1.1.70 ผู้ใช้รายงานว่าเล่นและ Headless ผ่านบนโทรศัพท์จริง ดู `CHANGES.md` และ `VERIFICATION.md`.

## ORQ-03 · พฤติกรรมเดิมใน 1.1.72–1.1.75 · งาน Godot หยุดตอนผู้ใช้ไม่อยู่กดอนุมัติ

อัปเดต: ตั้งแต่ 1.1.76 ใช้การจำสิทธิ์เฉพาะเกมแทนช่องติ๊กล่วงหน้า ดู ORQ-06.

บันทึกงานจบด้วย `ORQEN_MANAGED_GODOT_NOT_VERIFIED` เมื่อไม่อนุมัติหรือหมดเวลารอ นี่ไม่ใช่ผลล้มเหลวจาก Godot และไม่ใช่ `ORQ-01`. เพิ่มทางเข้าโหมดสิทธิ์ที่ไอคอนล็อกข้างอัปโหลด; คงค่าเริ่มต้นและนโยบายเดิม ไม่ให้งานอนุมัติตนเองหรือกดข้ามคำขอที่เปิดอยู่

การอนุมัติ Godot ล่วงหน้าต้องเลือกเองในโหมดสูงสุด ผูกกับแชต, โปรเจกต์ และโฟลเดอร์เกมที่จะตรวจของงาน Managed ถัดไปเท่านั้น สิทธิ์ใช้ซ้ำภายในงานนั้นเพื่อแก้และตรวจใหม่ได้ตามเพดานเดิม แต่ไม่ถาวร ไม่ข้ามโปรเจกต์ ไม่คงอยู่เมื่อโปรเซสแอปปิด และหมดอายุหลัง 30 นาทีถ้าไม่ใช้ การทดสอบรันสคริปต์ด้วยสิทธิ์แอป จึงใช้กับเกมที่เชื่อถือได้เท่านั้น การแก้ไขทับที่ต้องตรวจ การลบที่กู้คืนไม่ได้ คำสั่งเชลล์แบบกว้าง และการดำเนินการภายนอกที่มีข้อจำกัดยังไม่ถูกปลดล็อก

ทดลองบนมือถือ: เปิดแชตเกม → ล็อกข้างอัปโหลด → อัตโนมัติสูงสุด → ติ๊กทดสอบ Godot → บันทึก → ส่งงานหรือกดทำต่อ แล้วตรวจว่าไม่ถามทดสอบซ้ำในงานนั้นและไม่ส่งสิทธิ์ไปโปรเจกต์อื่น.

## ORQ-04 · 1.1.73 · งานที่ยังแก้ไฟล์ต่อเนื่องหยุดด้วยเพดานบริบท

รายงาน: แผนยังอยู่ขั้นแก้ UI และมี `edit_file` ที่สำเร็จต่อเนื่องก่อน `ORQEN_MANAGED_BUDGET: context`. ไม่ใช่เพดานจำนวนเครื่องมือตาม log หรือการขออนุมัติ ตัวส่งเดิมย่อเฉพาะเนื้อหาผลอ่านไฟล์เก่า แต่สะสมคำขอแก้ไฟล์และผลอื่นไว้เต็ม ทำให้ทั้งหน้าต่างโมเดลและบริบทในหน่วยความจำอาจเต็มแม้ยังคืบหน้า

การแก้: ก่อนชนเพดาน ย่อผลอ่านก่อน จากนั้นพับชุดเก่าที่จับคู่คำขอกับผลครบ เก็บสรุปสั้น ไม่แก้แชตจริง แผน หลักฐานเดิม หรือไฟล์ที่เขียนสำเร็จ คงคำสั่งผู้ใช้ คู่ที่ยังไม่ครบ คู่ล่าสุด และ opaque native checkpoints. ถ้าผลอ่านล่าสุดยังใหญ่เกินไป ส่งส่วนที่อ่านได้โดยระบุว่าเป็นตัวอย่าง. ไม่แปลว่าไม่มีข้อจำกัด: เพดานโมเดล ขนาดคำขอเดี่ยว เวลาที่รัน งบโทเค็น และตัวกันงานที่วนซ้ำยังอยู่. การทดสอบล้มเหลวและการปฏิเสธสิทธิ์ไม่ถูกย้ายเป็นสถานะผ่าน.

ในเมนูล็อกให้เลือกใช้กับทุกโปรเจกต์เมื่อผู้ใช้ตั้งใจแทนที่โหมดเก่า ปกติยังคงตั้งเฉพาะโปรเจกต์. การเปิดโหมดสูงสุดทั่วแอปไม่ได้อนุมัติ Godot ทั่วแอปหรือเพิ่มสิทธิ์ภายนอก.

## ORQ-05 · 1.1.75 · ต้องการสิทธิ์โปรเจกต์แบบตั้งครั้งเดียว

อิงตำแหน่งเมนู 4 ระดับและการยืนยันตัวตนเมื่อเปิดระดับสูงสุดจากเอกสารสาธารณะของ [AndroidHarness](https://github.com/Sanuu7/AndroidHarness/blob/main/FEATURES.md) ไม่ได้นำโค้ดหรือสิทธิ์ root/shell มาคัดลอกมาให้ Orqen.

ชั้นสูงสุดที่เจ้าของเลือกและยืนยันด้วยรหัสเครื่องถูกบันทึกจนกว่าจะเปลี่ยน ไม่ต้องติ๊ก Godot และไม่มีเวลาหมดอายุสำหรับสิทธิ์แก้ไฟล์. การอัปเดตจะไม่เพิ่มสิทธิ์แก่ค่าเดิมโดยอัตโนมัติ ให้เลือกใหม่หนึ่งครั้ง. ตั้งค่าให้ใช้กับทุกโปรเจกต์ได้ และเลือกโหมดต่ำลงแยกโปรเจกต์ได้ในภายหลัง.

งาน Managed ที่รองรับไฟล์ข้อความในเวิร์กสเปซจะลบหรือเขียนทับแบบเสี่ยงได้เองเมื่อสร้างและตรวจสำเนาคืนค่าได้. สำเนาอยู่ในพื้นที่ส่วนตัวของแอป, จำกัดจำนวนและพื้นที่, ไม่ลบสำเนาเก่าให้อัตโนมัติเมื่อเต็ม. ไปที่เมนูเครื่องมือโปรเจกต์ → กู้คืนไฟล์; ถ้ามีไฟล์ชื่อเดิม ให้คืนเป็นสำเนาแยกโดยไม่ทับของใหม่. ไฟล์ป้องกัน, คำสั่ง shell ที่เสี่ยง, การรันสคริปต์เกม, การลบทั้งโปรเจกต์ และสิทธิ์ภายนอกไม่ถูกปลดล็อกด้วยโหมดนี้. ผู้ให้บริการแบบ Native CLI ยังมีกฎของตัวเอง.

## ORQ-06 · 1.1.76 · สองช่องติ๊กในเมนูสิทธิ์ทำให้เข้าใจผิด

เหลือ 4 ระดับ เลือกแล้วบันทึกสำหรับทุกโปรเจกต์ (งานรอบใหม่). ไม่มีสวิตช์ใช้กับทุกโปรเจกต์หรืออนุมัติ Godot 30 นาทีแล้ว. การเปิดระดับสูงสุดยังยืนยันรหัสเครื่องและไม่ตอบคำขอที่เปิดอยู่แทนผู้ใช้. การลดระดับที่เมนูหลักล้างสิทธิ์รันเกมที่จำไว้.

Godot ใช้ UID เดียวกับแอป จึงไม่ให้เปิดเกมใดๆ โดยอัตโนมัติเพียงเพราะเปลี่ยนระดับทั่วแอป. ในระดับสูงสุดที่เจ้าของยืนยันแล้ว การขอรันครั้งแรกของเกมที่มีรากแน่นอนมีปุ่ม “อนุญาตเกมนี้เสมอ” ในคำขอตรวจของ AI หรือในหน้าเล่นเอง. ค่านี้จำตามโปรเจกต์และโฟลเดอร์เกม ไม่มีเวลาหมดอายุ ใช้กับ Headless และปุ่มเล่นบนเครื่อง; ยกเลิกได้ในหน้าเกม. การอนุญาตครั้งเดียวไม่ให้สิทธิ์ถาวร. โหมดอื่นยังขออนุมัติในการรันจริง. ไม่ใช่สิทธิ์รันเชลล์หรือรันเกมอื่น และไม่เปิดเกมขึ้นมาเองบนหน้าจอ.

## ORQ-07 · 1.1.77 · Headless ผ่านไม่เท่ากับภาพและการเล่นผ่าน

หน้าจอใหม่มีการตรวจ Headless การตรวจภาพ และการเปิดเล่นเอง แยกหลักฐานกัน. ตรวจภาพใช้ตัวเล่น Android ที่มีอยู่ (Android 11+) กับ PCK สำเนาที่เพิ่ม Probe เฉพาะการทดสอบ; ไม่แก้ซอร์สเกมและใช้โฟลเดอร์เซฟเฉพาะรอบทดสอบ. Probe รอการวาดภาพ เก็บ Viewport ก่อน/หลังอินพุตจำลอง และพยายามกดปุ่ม Start/Play/เริ่มที่แสดงอยู่เมื่อพบเพียงหนึ่งปุ่ม. รายงานแยกภาพเกือบดำ, ไม่พบหรือพบหลายปุ่ม, ปุ่มไม่ตอบ, ปุ่มตอบและพบหรือไม่พบการเปลี่ยนฉากหลัก. ไม่สรุปว่าภาพผ่านเทียบแบบหรือทุกปุ่ม/ทุกฉากทำงาน และไม่ทดสอบสัมผัสจริงหรือ APK เกมฉบับเผยแพร่.

ปุ่มตรวจภาพไม่เปิดเกมอื่นหรือส่งภาพออกนอกเครื่อง. ยังใช้สิทธิ์เฉพาะเกมจาก 1.1.76. ถ้าผลไม่ครบหรือหมดเวลาให้รายงานตามจริง ไม่แสดงผ่านด้วยการคาดเดา.

## ปัญหาเก่าที่ควรแยกเวลาไล่สาเหตุ

| ปัญหา | สิ่งที่แก้/วิธีแยก | หลักฐานและข้อจำกัด |
|---|---|---|
| `ORQEN_OUTPUT_LIMIT` | 1.1.69 เก็บผลเครื่องมือที่จบสมบูรณ์ แยกคำตอบที่ถูกตัดทิ้ง และลองต่อจากความคืบหน้าจริง | ทดสอบด้วย provider จำลอง; ไม่รับประกันว่าผู้ให้บริการจริงจะไม่ตัดคำตอบ |
| `ORQEN_MANAGED_WAIT_EXHAUSTED` | 1.1.69 เพิ่มการรอและลองต่อแบบมีขอบเขต ไม่ถือว่าการอ่านข้อความซ้ำคือความคืบหน้า | ถ้าผู้ให้บริการล่มยาว ยังต้องหยุดพร้อม checkpoint; ไม่ใช่ Godot พัง |
| `ORQEN_MANAGED_BUDGET` หรือเรียกเครื่องมือซ้ำ | คงขีดจำกัดไว้ ใช้ความคืบหน้าที่เกิดจริงแยกจากลูปที่ซ้ำ | เมื่อพบอีกให้ระบุว่าเพดานใดหมด ไม่แนะนำให้ปิดทุกขีดจำกัด |
| งานจบแต่แจ้งเตือนว่าทำงาน / ลบโปรเจกต์ไม่ได้ | 1.1.68 จำกัดการตรวจเฉพาะงานจริงของโปรเจกต์นั้นและจบแจ้งเตือนเมื่อสถานะสิ้นสุด | ยังต้องทดสอบแจ้งเตือน/ตำแหน่งบนมือถือ; ห้ามปลดงานบิลด์ที่ยังทำอยู่จริง |
| ส่งคำสั่งแทรกแล้วค้างในคิว | 1.1.68 ให้ Managed แสดงข้อความทันทีและนำไปใช้ที่จุดเปลี่ยนที่ปลอดภัย; “อ่านแล้ว” หลัง provider ตอบ | ไม่ยืนยันว่า CLI ทุกตัวให้ผลเหมือน Managed |
| GitHub Actions ของ Kyzer Pixel ไม่เริ่ม | เคยได้รับ HTTP 422 “Actions has been disabled for this user.” แยกจากปัญหาซอร์สหรือ YAML; ตัวเล่น Godot ในเครื่องไม่พึ่ง Actions | ไม่ได้ยืนยันว่าบัญชี GitHub เปิด Actions กลับมาแล้ว |
| ชื่อ DeepSeek Harness ในข้อความอนุมัติเดิม | แบรนด์ที่ต้องใช้ในข้อความผู้ใช้คือ Orqen Harness; ชื่อภายใน runtime/provider อาจต่างกัน | การแก้หลักฐานในครั้งนี้ไม่ใช่งานตรวจชื่อทุกหน้าจอ |

## ข้อจำกัดที่ยังควรรักษา

- การรันสคริปต์เกมต้องผ่านการอนุมัติในขอบเขตโปรเจกต์ที่เชื่อถือได้; อย่าตีความการปฏิเสธเป็นเกมพังหรือผลผ่าน
- `ORQEN_OUTPUT_LIMIT` และ `ORQEN_MANAGED_WAIT_EXHAUSTED` เป็นปัญหาการตอบของผู้ให้บริการ ไม่ใช่หลักฐานว่าเกมเสีย; ใช้ checkpoint และ retry แบบมีขอบเขต
- การเล่นได้บนโทรศัพท์เครื่องหนึ่งไม่รับรองการเล่นทุกฉาก ทุกโปรเจกต์ หรือทุกอุปกรณ์

## ORQ-08 · 1.1.78 · ผู้ให้บริการตัดคำตอบหลังแก้หลายรอบ

ผู้ใช้รายงาน `ORQEN_OUTPUT_LIMIT` ในงาน Godot ที่มีการอ่านและแก้ไฟล์ต่อเนื่อง อาการนี้ไม่ใช่หลักฐานว่าตัวเกมผิด ก่อนหน้านี้ retry ขอให้ตอบสั้นลง แต่ยังใช้ประวัติคำสั่ง/ผลเดิมจนหมดรอบ ระยะกู้คืนใหม่ย่อคู่ tool call/result ที่จบแล้วเมื่อถูกตัดซ้ำ ใช้แผนที่ค้างและขอทีละการกระทำ สรุปประวัติไม่ใช้แทนหลักฐานทดสอบ และเก็บผลตัวตรวจล่าสุดเต็มเมื่อเป็นขั้นล่าสุด คำตอบไม่ครบจะไม่ถูกใช้รันเครื่องมือ การปฏิเสธบริบทจากตัวตรวจของแอปก่อนส่งคำขอจะลองใหม่ครั้งเดียวถ้ามีสิ่งที่ย่อได้

ยังหยุดเมื่อเจ้าของกดหยุด ต้องอนุมัติ เจอข้อจำกัดที่แก้เองไม่ได้ หรือพยายามหลายครั้งโดยไม่คืบหน้า ไม่เริ่มงานใหม่ ไม่เปลี่ยนผู้ให้บริการเอง ไม่เปิดงานเองหลัง Android บังคับปิดแอป ไม่ได้เปลี่ยนกลไก build/CI หรือเงื่อนไขการตรวจ Godot จริง.

## ORQ-09 · 1.1.79 · แผนปนกับผลเครื่องมือและไม่เห็นความคืบหน้าในแชท

เดิมหน้า Status วางแผนและรายงานไว้ในรายการเดียว ไอคอน error อาจอาศัยข้อความ “completed” แม้ผลล้มเหลว และคำอัปเดตสั้นของผู้ให้บริการถูกย้ายเข้าแถบเครื่องมือ. แยกสามแท็บและใช้ผลแบบ Boolean ที่มีอยู่จริงก่อนเดาจากข้อความในประวัติเก่า. เปิดแผนเพื่อดูจำนวนขั้นที่เสร็จ ขั้นปัจจุบัน และเวลาที่สังเกตได้ตั้งแต่เริ่มขั้นในรอบนี้; ช่วงรอภายนอกที่มีสถานะเฉพาะจะไม่เพิ่มเวลาในขั้นนั้น. ไม่สร้างเวลาย้อนหลังให้รายการเก่าที่ไม่มีข้อมูลเมื่อเปิดใหม่. แชทแสดงคำอัปเดตสั้นจาก public assistant content เมื่อมี; Managed plan เพิ่มข้อความเริ่มขั้นเมื่อไม่มีคำอัปเดตนำหน้าในช่วงนั้น. ไม่แสดง reasoning stream หรือโค้ด และไม่เปลี่ยนการทำงาน/สิทธิ์ของเครื่องมือ.
