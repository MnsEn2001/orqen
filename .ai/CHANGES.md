# สิ่งที่แก้ไปแล้ว / Shipped changes

## 1.3.16
- `ManagedNodeCheck` and `ManagedNodeCheckRuntime`: fixed compiler/Vitest argument lists, guarded selected package path with pnpm local-store support, exact manifest/config/target/binary fingerprint review, fresh project/root identity, private temporary HOME, no agent credential injection, limits and teardown, and filtered exit receipts.
- `ManagedDshSession`, `DshRuntimeBridge`, `ParallelProjectWork`: advertise a dedicated tool in normal Website/General Project Chat, require an exact live owner approval, limit attempts (allow another after verified edits), and return success, failure or no-execution outcomes. Restricted scopes are unchanged.
- `ManagedWorkJournal`: an exact working `Typecheck: <package_path>` or `Vitest: <workspace-relative test-file>` step can use matching trusted local evidence without closing broader checks. Approval is not persisted or reused; exact active proof is transient.
- `ManagedNodeCheckTest`: approval at Full Access, route gating, stale review, project-package paths, link confinement, false pass prevention and redacted evidence.

## 1.3.15
- `ScopedFilesPush`: added an explicit local repair entry point under the existing per-workspace Git lock. Reconstruct stale PRoot loose objects from the current bucket only, verify the decompressed Git object ID, and save the exact original link records and a verified object copy outside the project before any atomic replacement. Original backing files remain untouched.
- `MainViewModel`, `OrqenApp`, English/Thai Files strings: expose the same confirmed local action in main and parallel workspaces. Keep a scoped busy ticket, exclude active project work and transfers, and report no-change / repaired / not verifiable outcomes. No remote action or account change.
- `ScopedFilesPushTest`: exercise the moved checkout using real Git, including unchanged staged/unstaged/untracked work, private recovery copy, rejection of unrelated and missing links, wrong object contents, stale workspace, and unavailable backup path.

## 1.3.14
- `ProjectChatPushRequest`, `MainViewModel`, `OrqenApp`: direct owner work-chat intent launches the shared Files review for the same project/chat. Supported branch names match the observed Git branch; existing repo, account, workspace and confirmation checks still gate publication.
- `ManagedProjectTools`, `ManagedSourceIndex`, `ManagedYamlSyntax`: allow bounded literal search for more document types; use SnakeYAML composition for non-executing, bounded structure checks.
- `ManagedEditRisk`: allow byte-verified recovery of the exact progress note; other protected paths and symlinks remain blocked by existing gates.
- `ManagedWorkspaceCapabilities`, `ParallelProjectWork`: report actual MCP registrations and decouple normal project MCP grant selection from DeepSeek checkpoint support. No cross-project grant and no new generic runner.

## 1.3.13
- `ManagedWorkPlan`, `ManagedWorkJournal`, and `ManagedDshSession`: optional real prerequisite edges, durable owner defer/retry, automatic deferral only after an actual protected-path denial with another eligible step, unchanged completion/verification guarantees, and bounded oversized batch handling.
- `ManagedProjectTools`, `ManagedEditRisk`, `ManagedDshSession`: exact SQL edits use the verified private copy mechanism; no bypass if backup fails. Protected layout is explicit. Move approval is automatic only for a verified same-workspace operation under live explicit maximum access; the guarded native path still rejects overwritten targets, links and unsupported filesystems.
- `DshRuntimeBridge`, `MainViewModel`, and plan-status rendering: commands are recognized from the owner’s saved stopped task, preserve step numbering, and never silently complete a deferred step.
- `ScopedFilesPush`: distinguish local GIT-CONFIG, GIT-SHARED, GIT-LIMIT, GIT-LINK and GIT-READ. No bypass or force push. The web preview resolver only selects the scoped static entry or trusted project terminal preview URL; manual navigation remains available.

## 1.3.12
- Added `ManagedWorkspaceMoves`, scoped app-owned JNI no-overwrite rename/mkdir, guarded approvals, source/destination checks, and typed workspace receipts in the managed plan journal and activity log.
- Added managed capability notes, explicit failure/blocked handling in parallel completion, and stronger file-search result states in managed and Global evidence routes.
- Enabled controlled Project Chat writes to the exact progress note path with scoped validation and a regression for exact editing of a 15,070-byte document. Kept hidden path and credential guards for other writes/moves.

## 1.3.11
- Added a tab-specific `imeAnimationTarget` reservation in `ImeMotion` and `RootScreenHost`; the actual keyboard still uses Android animation. Central Chat's existing shared composer, history and draft are retained.
- Added two Files Push intents in main and concurrent workspaces, with checked workflow eligibility, clear disabled states, exact commit tracking and a warning about existing repository push workflows.
- Split local Git metadata/config/read failures from remote authentication, branch, permission and network conditions. Revalidate and normalize only verified Git loose-object emulation; keep approved checkout, destination and non-force publishing rules.

## 1.3.10
- Adjusted `GlobalAssistantScreen`, `AssistantTranscript` and `GlobalChatTailPolicy`: keyboard sizing stays with root navigation, row keys and content roles remain stable, and history updates no longer pull an older scroll position down.
- Updated `ScopedFilesPush` to accept standard clone tag options and validated fetch-only GitHub upstream metadata; Files Push still binds to reviewed origin and current branch.
- Aligned Developer Diagnostics, runtime self-test, runtime lifecycle display, and provider engine selectors with `RuntimeEngineIdentity` so the managed engine is Orqen Harness, separately from the provider and model.

## 1.3.9
- Added ProjectTerminalRuns, exact terminal ownership/approval routing and project-local ordinary-shell home/temp/cache bindings. Stopping or clearing one project never affects another project's terminal run.
- Routed main and parallel Files Push through ScopedFilesPush with a destination review and no shared temporary script. Independent build observers check exact identity and are not blocked by another project's active repair slot.
- Restricted the ProjectMcpSession catalogue and invocation to live per-project grants even at maximum.

## 1.3.8
- Added WorkspaceBlockerReport and integrated it with primary/parallel terminal failure and managed continuation paths. Added regression checks for file isolation, no-injection and safe classification.
- Added the Providers shortcut beside the notification bell; Settings jumps directly to provider management, and Back returns to the actual entry screen.
- Compacted Home sections and cards, added explicit active-work indicators, and moved project permission controls to the shared composer in both primary and parallel views.

## 1.3.7
- Connected app-managed file recovery directly to explicit project maximum in both primary and parallel managed sessions. Existing Global chat/call direct edits keep their own verified backup path; a delegated run honors the target project's selection.
- Added verified Node.js and pnpm private-runtime installs to the managed tool catalogue. Explicit maximum may install without a prompt; other levels ask. No URL, arbitrary package or command field.
- Added per-project GitHub Actions-only override (inherit, on, off), Android toolchain-missing cloud fallback for validated linked repositories, and controlled Flutter CI setup for root or apps/mobile. Flutter setup does not dispatch or deploy.

## 1.3.6 — Android dashboard and shared signing import
- Android app badge opens full-screen **Build**, **Signing key**, and **Health** tabs, with visible GitHub Actions and local build actions and a rebuild/install-over icon.
- Android status uses a single project-scoped build attempt and does not use package inspection as a build status. The detail page retains run, commit, logs, APK compatibility and installer controls.
- Explicit local builds use the imported original signer in the app process and verify the signed APK before reporting success. Vault entries remain scoped; the user can import the same key for an authorized linked repo without adding it to source control or changing GitHub Secrets immediately.

## 1.3.5 — Android rebuild, install-over and original signing key
- The GitHub snapshot lacked the scoped provider key-list accessor and AndroidX Gradle flag. Restored the existing metadata-only accessor under ScopedProviderAccess and set AndroidX for clean checkouts; no credentials were migrated.
- CloudBuildEngine, ProjectPublisher, GitHubApi, AndroidRebuildEvidence: use exact Files push or user-requested rebuild; require a new attempt for a completed clean HEAD. Automatic repair/publish rechecks live repository, root, branch and source and limits touched files.
- MainViewModel and OrqenApp: Android-only rebuild and reinstall icon, approved use of GitHub Actions, exact verified APK handoff, Files push result notification and signing import.
- ProjectSigningBootstrap: verify and save an owner-selected PKCS12/PFX, BKS, or supported JKS key without overwriting existing keys or Secrets. Game/Web and the Orqen release signer are unchanged.

## 1.3.4 — Explicit maximum access and direct project work
- VoiceModelReply, AssistantCatalog, AssistantExecutionScope: explicit maximum is the single no-repeat-review gate across global text/voice and scoped assistant calls; lower modes unchanged.
- AssistantDirectProjectTools and MainViewModel: direct file writes/exact edits/single-file deletion, attributed project chat messages, native deletion-confirmation request; reuse project binding, transfer lock and private recovery. Existing delegate/watch remain available.
- AssistantTurnBudget: bounded multi-file operations and exact repeat deduplication in maximum mode. ProjectMcpSession and ManagedDshSession: checked compatible MCP auto-invocation, live maximum revocation and opaque project-deletion/execution guard.
- AssistantSkillLifecycle: automatic curated skill installation via the existing queue. AgentTranscriptPersistence: track most recent pending transcript to preserve offscreen message updates.
- Thai/English permission copy; version 1.3.4 (2159).

## 1.3.3 — Continuous voice interruption and local utilities
- `voice/SpeakerBargeCapture.kt`, `SpeakerBargeEvidence.kt`: retained PCM feed across TTS halt; segmented input and final results, adaptive frame-counted quiet endpoint (1.1 s), bounded final wait (2 s), max 60-second spoken-candidate guard, short pre-roll/queued audio, echo filtering and final-only transcript aggregation. No raw audio persistence. Preserve wake-only route.
- `voice/VoiceCallService.kt`: capture begins before TTS, modern earpiece uses same candidate with optional AEC, speaker still requires AEC. Show interim words/mic activity; fallback/reopen after missing final; queued work announcements cannot steal the microphone during listening. Existing permissions/ticket/focus safeguards and explicit controls retained.
- `voice/AssistantUtilityTools.kt`, `AssistantTools.kt`, `AssistantExecutionScope.kt`, `GlobalAssistant.kt`: registered and dispatched five bounded local deterministic tools in both Global and project scopes with READ risk. Explicit numeric Global arithmetic handled locally. No new Android permission or cross-project device access.
- English/Thai notice for unsupported speaker barge-in; focused endpoint and utility tests. Version 1.3.3 (2158).

## 1.3.2 — IME motion and input responsiveness
- Added shared `ui/ImeMotion.kt`: bottom bars remain measured during keyboard transitions; content bottom extent is max(navigation height, IME height), avoiding an abrupt size change and duplicate padding. Added deterministic extent/continuity tests.
- `OrqenApp.kt`: root, main and concurrent project scaffolds consume padding; project draft effect watches snapshot changes rather than invalidating the parent for each character. Terminal visibility is derived instead of observing per-pixel inset values in composition.
- `MainActivity.kt`, `CompanionDashboard.kt`, `GlobalAssistantScreen.kt`, `GlobalAssistantConversation.kt`: narrow appearance/turn-state subscriptions.
- `MainViewModel.kt`, `AppPreferences.kt`: serialized I/O for parallel draft writes, synchronized draft-file mutation. Settings, Agent, Skills, Rea, Home and Global Chat consume their scaffold padding before additional inset handling. Preserve existing navigation, provider routing, permissions, project separation and signing key.
- Version 1.3.2 (2157).

## 1.3.1 — Companion Dashboard
- `ui/OrqenApp.kt`: Home/Chat/Projects root tabs, preserved settings/provider/goal and project routes, one root global-text approval dialog, explicit default blue root accents without overriding saved palettes.
- `ui/CompanionDashboard.kt`, `CompanionDashboardPolicy.kt`: actual goal ledger and project-owned status rows, today/attention counts, real navigation and compact composer. No sample tasks.
- `ui/GlobalAssistantScreen.kt`, `GlobalAssistantConversation.kt`, `MainViewModel.kt`, `AssistantAccessButton.kt`: shared draft, lifecycle-owned single typed turn, retained provider/attachment/access/call controls, explicit stop and approval.
- English/Thai resources, focused dashboard and conversation tests, version 1.3.1 (2156).

## 1.3.0 — Companion foundation
- Follow-up packaging: signed online ARM64 APK from the identical delivered source; release lint and 27 filtered startup/Companion/tool tests passed. No code changes or new signing key.
- Recovered the missing clean-checkout `gradle.properties` and `data/ScopedProviderCredentials.kt` from the matching 1.2.51 Source ZIP (all files tracked at Git HEAD matched byte-for-byte). The restored file is only the existing vault accessor code, no account credentials.
- Added `companion/` goal policy, AtomicFile ledger, scheduler/notification, exact receipt dispatcher and reviewed Global tools; `CompanionScreen` reached from Global assistant.
- `MainViewModel` queues compatible work using pinned project/chat/root/model/permission; `GlobalVoiceCoordinator` carries companion grant across persistence and deduplication.
- `VoiceModelReply` connects shared Global Chat/Call to goal controls and bounded opt-in Global memory recall. No new provider dependency or automatic inference polling. Added focused state-machine/dispatcher tests.

## 1.2.51 — Multiple deletion and explicit merge
- Bulk delete reviews exact paths, requires a separate confirmation, validates the full local selection and stages entries before irreversible cleanup. On a pre-commit error previously staged entries are restored if still possible.
- Same-project move or copy offers an explicit update when names match. Same-kind directories merge, identical files keep the destination copy, changed files are replaced, and existing-only files stay. The move uses a local rename journal and can restore both the original destination and the incoming entries on a recoverable runtime error.
- The connected GitHub clone retries a verified empty repository without selecting a nonexistent branch, then sets its unborn HEAD to the selected default branch. Existing branch errors for nonempty repositories still fail. No initial content or automatic push.

## 1.2.50 — Batch directory identity and quick selection
- Pin source/target identity during manual transfers. Keep real replacement and no-overwrite checks, and validate queued source-file data using size and modification time. Manual workspace binding uses stable Android fallback identity when the provider omits its key.
- Files selection: right-hand range handle with edge scrolling, long-press range selection, select shown and clear. Selection alone never executes a transfer. Existing selected folders still cover their contents.

## 1.2.49 — Separate local transfer from import
- Same-project manual File transfers no longer reuse ZIP import or provider protected-name filters. The picker accepts normal configuration directories, and the filesystem operation handles existing configuration files without disclosing their contents.
- Retain canonical workspace validation, no-follow, project-owned Git/signing/chat/staging guards, and no-overwrite/rollback. Messages distinguish reserved paths, missing entries, unusable paths and changed locations.

## 1.2.48 — Workspace file transfers
- Shared Files tab now supports multi-select with individually checkable files/folders, a persistent action strip, and a destination picker that starts at project root.
- Added `WorkspaceTransfer` and project-scoped ViewModel admission/refresh. No replace or merge. Roots are pinned, protected entries/symlinks rejected, and copies are streamed through private staging.
- No build workflow, permissions, backup schema, or Git remote behavior changed.

## 1.2.47 — Workspace system boundaries
- Added `workflow/{android,game,website}` with a selected-workspace binding and one typed route per project. Explicit types override mixed assets. APK action planning distinguishes the Android app from game export; only an Android app gets automatic Android Actions source repair.
- Active/parallel UI and Managed runtime use the same lane policy. Reject an out-of-lane Godot request even if a model emits the name, and revalidate active scope/account/repository/previous result before saving a passive Android sync. Preserve scoped chat follow-up, signing and CI proof checks.
- Read [workspace architecture and contributor directions](../docs/architecture/WORKSPACE_WORKFLOWS.md). No project, backup, credential or chat schema migration.

## 1.2.46 — Scoped Android recovery
- CloudBuildEngine prefers failed-step evidence for the exact attempt, retries a late diagnostic read, falls back to bounded step or failed-job logs, and never treats a skipped signer as a signing failure.
- BuildLogParser requires a credential failure, not incidental keystore or dependency-resolution words. Compiler fixes publish new commits; repeated diagnostics are not progress when lines move or errors alternate.
- The typed workflow registry has stable lane keys, rejects duplicate registrations, and returns a no-build general route for unrecognized types. This is a code extension point, not runtime installation of arbitrary handlers.
- MainViewModel and ParallelProjectWork share the primary Android-application admission rule. Explicit APK game exports keep their existing path. Web preview, Godot verification and build logic are unchanged.
- See [the lane separation plan](BUILD_LANE_ARCHITECTURE_1_2_46.md) for scope and the next migration steps.

## 1.2.45 — Android Actions default and saved-plan handoff
- CloudBuildStore defaults Android APKs to Actions; a saved local selection remains local. Account state and preferred build route no longer overwrite each other.
- ManagedWorkJournal bridges the saved Stampak source-review/limitations step to real APK build evidence. MainViewModel admits explicit Continue or the Android build action for the same saved project/chat/root, without requiring the coding provider again unless more model work is needed.
- Preserve proof requirements for current commit, provenance, verified signed APK and actual runtime tests; website and game build lanes are unchanged.
- Give new cloud Android plans a distinct APK build step instead of repeating local Kotlin checks. Eligible live project turns hand the build to the manager without a button press; the selected parallel project rechecks a blocked build slot after other work releases it. Respect no-build instructions and keep restricted/project-only lanes isolated.

## 1.2.44 — project toolbar and completion recovery
- AndroidAppInstaller and MainViewModel settle the exact Xiaomi-family external installation on return with byte-level verification. Normal framework callbacks still deliver an outcome when optional package data or the confirmation action is absent.
- CloudBuildUi uses fresh confirmed cloud status or a live local operation, distinguishes installing from building, and checks the installed package/signers/version and file fingerprint on an IO dispatcher. New build progress still takes precedence over older installation evidence. Retry/status are separate from owning the chat queue.
- WebWorkspaceToolIcon and BrowserWorkspaceScreen subscribe to selected tab and project-scoped agent operation flows. GodotLocalGameButton shows actual studio activity and headless outcome. The APK game lane reuses the Android build presentation without changing its game icon.
- GitHub settings and linking dialogs display the same bundled Orqen logo; OAuth flow and selected account are unchanged.
- MainViewModel and AgentRunHost reconcile an authenticated runtime session change or a scoped durable terminal receipt. Follow-ups recheck actual owner releases within the original project/chat/root even if no UI update followed job completion.

## 1.2.43 — Files push / APK status
- Standard and concurrent Files pushes hand off the confirmed project, repository, default branch, and SHA to passive Actions tracking. The Android icon reflects waiting, building, verified APK download, or failure for that commit only. No external writes are added.
- Observed status is persisted per project. Keep previous APKs until a separately verified artifact is available. A missing run or long wait has a refreshable stopped state, not a success or permanent spinner.

## 1.2.42 — Startup hotfix
- Initialize the published MainViewModel state beside its backing flow; start runtime, setup, steering, and voice subscriptions only after all ViewModel fields exist. Preserve the original relative order of subscriptions and migrations.
- Version CrashGuard counters so an old crash-loop does not block a fixed APK. Keep the prior crash report and all user files.


## 1.2.41
- Both Files-tab commit/push paths explicitly offer automatic local message preview or validated manual text, and retain the existing destination and authorization checks.
- V2 encrypted backups transfer existing project identities, portable settings, provider and MCP bindings, skills, chat/call history, the agent event ledger, and persisted task context. Project-only imports stay additive. Full restore is limited to an empty installation.
- Portable keys are re-encrypted using the destination Android Keystore in a single preference update. Nonportable Android permissions, live browser sign-ins, in-flight remote requests, app signing keys, temporary caches and raw Keystore material are not copied.

## 1.2.40 — Recovery planning and live activity age
- A genuine Managed file/ZIP failure, supported syntax failure inside a work plan, or failed local Godot test creates a separate recovery incident. The model must publish diagnosis, targeted fix, and recheck steps before the next repair mutation or retry of the same check. The original plan and completed evidence stay intact.
- The fourth AI Status tab, Recovery, shows the actual diagnostic, recovery steps, and status. Runtime snapshots go to the originating project and chat for both ordinary and concurrent workspaces. Recovery payloads are not copied into the regular tool activity or transcript exports as raw JSON.
- The Activity tab uses real tool receipts to show an active operation's elapsed time or the latest completed operation's relative age. Missing timestamps are not invented. The time display updates locally without a provider request.

## 1.2.39 — Direct APK signing
- Reused the verified, unchanged ARM64 app build. Added a signing script that rejects a missing key or certificate mismatch and does not generate, delete, or rotate keys. Store the project signer in the Git-ignored .signing/ directory; keep a recoverable private backup outside temporary build machines.

## 1.2.39 — Repository setup and project execution
- Offer linking an existing GitHub repository, creating a new repository, or postponing setup after creating a normal local project or confirming the type of an imported ZIP. A selected project's repository can be opened later under Settings → GitHub → Repository by project. Repository-only setup creates and connects an empty repository without pushing, adding a workflow, enabling GitHub Actions, or starting a build.
- Show and apply the same selected-root workflow in primary and concurrent workspaces. Android builds its own Gradle application, web uses web preview/tools, and game uses the active engine/browser or an explicit APK export. Embedded scripts, websites and assets remain ordinary editable files.
- Settle the exact finished work and resume only the matching project/chat/root queue when the live blocker ends. A genuine APK wait remains a build phase, not a live AI turn. Late terminal events and checkpoints do not prematurely unlock a different task.
- Apply a plan-first gate to Managed workspace changes. Read-only inspection and normal chat still work; a model cannot apply a file change before publishing its task plan. Native or external tool paths do not inherit this gate.

## 1.2.38 — Workspace imports and project accounts
- Project Files uploads from the root or any folder, including a separate idle workspace while another project runs. Stage picker data locally and compare bytes rather than timestamps. Skip identical content; ask for Replace/Update, numbered copy, or cancel when an existing entry differs. Folder updates merge, never delete unrelated destination files, and protect against stale confirmations, unsafe paths and mismatched file/folder types.
- New-project ZIP intake reports omitted metadata/credentials before creating a project. A filtered import never saves or attaches the unfiltered original ZIP. Explicit workspace archive extraction remains strict.
- GitHub account button next to shortcuts; display stored per-project links on cards and workspace headers. The project list filter shows account counts, unlinked projects and recent, oldest or alphabetical order. Switching the global account does not rebind existing projects.
- Ask for confirmation before clearing remembered editing approval for the selected project.

## 1.2.37 — Main-app clean-install package
- Keep the original Orqen app label and `com.orqen.harness` package. Increment the build number to 2140; app behavior is unchanged from the corrected 1.2.37 source.
- Use manual Orqen self-updates for this signing lineage. The GitHub Actions key/behavior and project build lanes are unchanged.

## 1.2.37 Android build correction
- Move the no-repository Android auto-prompt guard to promptForRepositoryIfNeeded, not resolveProjectRepository.

## 1.2.37 source candidate
- Scope Android Actions to the selected Gradle app, respect game/web project lanes, hand off successful primary and ordinary parallel Android tasks to the existing APK build manager, and eliminate the unscoped delayed auto-publish fallback.

## 1.2.36 source candidate
- Add and switch GitHub logins in Settings and the repository picker. Verify account identity through the existing GitHub authorization path, invalidate cross-account UI state, and require the associated account for existing app-managed repository operations.

## 1.2.35
- Recover a missed opening audit transition in ManagedWorkJournal and ManagedDshSession. Use bounded successful source read receipts, keep conditional Godot/test gates unchanged, and surface the current step and missing evidence at an incomplete stop.

## 1.2.34
- Remove the cumulative Managed token hard stop. Reuse saved Context choices as a recurring history-compaction interval; keep usage tracking, recent tool evidence, and task ownership. A temporary HTTP 429 waits and retries the pending exchange with the same provider and without replaying completed tools. Explicit account/billing failures remain actionable errors.

## 1.2.33
- Add Upload folder below Upload files in the Files tab root and folder overflow menus. Use Android’s folder picker to stream the selected tree into the chosen project directory directly. Wire the folder action in the concurrent Files view without unlocking other edits there. Preserve chat attachments as a separate feature.

## 1.2.32
- Add bounded ZIP/ZIP64 indexing, asset pagination, and file-lane extraction into an unused directory. Stream ZIP attachments/project intake and add Android folder picking with preserved hierarchy and project/chat ownership.

## 1.2.31
- Add per-server project sharing, scope and live revocation checks, a scoped project catalogue, and one-time-reviewed MCP calls in Managed project chat and the scoped call loop. No automatic grants to newly created projects.

## 1.2.30
- Connect Antigravity project chat and the shared assistant loop to the existing Orqen tool pipeline using a bounded, tool-free account transport. Claude account profiles use the same assistant adapter; existing API and Claude coding runtimes are unchanged. Keep the selected account, model and scope, and reject unknown proposals before dispatch. Antigravity primary project runs also consume same-chat follow-ups at safe tool/model boundaries. Global users can also review and invoke an exact checked, enabled HTTPS MCP tool without giving any CLI native server access.

## 1.2.29
- Use the existing explicit maximum grant for bounded project code evidence in Global text, Global call and project call; recheck the workspace and recipient before disclosure. Enable recoverable local file deletion in scoped Managed work without an extra prompt when a private copy is verified.

## 1.2.28
- Persist a per-project provider for the next request, display queued choice while an existing run is pinned, and honor newer choices for Managed task continuation after recipient review.

## 1.2.27
- Enable Commit & Push in concurrent Files with a target-specific confirmation, dedicated runner, exact workspace/branch/remote binding and status kept per project.

## 1.2.26
- Move Resume beside Send, resolve matching saved provider/model for the running attempt, and keep live API-project notifications and Stop actions per run.

## 1.2.25
- Save exact stopped model tasks, expose Resume above the composer, and preserve safe explicit retries independently of automatic limits. Managed parallel checkpoints use the per-task mutation ledger. See SAVED_WORK_RESUME_1_2_25.md.

## 1.2.24
- ProjectCard has a clear header, full-width status strip and secondary metadata. Notification settings moved into the project menu. ProjectWorkBadge and ParallelProjectWork provide current scoped action and timing.

## 1.2.23
- Removed unrelated AI, Terminal, and build gates from workspace creation and import; register completed project directories and first chats without resetting the primary run. Git uses a unique mount and no agent bridge. Kept ZIP confirmation and serialized imports. See `MainViewModel.kt`, `WorkspaceProvisioning.kt`, and `OrqenApp.kt`.

## 1.2.22
- ManagedWorkJournal maps exact Godot verifier steps to real headless evidence and keeps a combined named report step open until its observed updates. See [handoff](GODOT_VERIFIER_PLAN_1_2_22.md).

## 1.2.21
- Share workspace navigation and project controls, expose scoped Managed plans and verified file activity, and show unresolved work only from the latest applicable plan evidence. See [handoff](WORKSPACE_NAVIGATION_AND_PENDING_PLANS_1_2_21.md).

## 1.2.20
- Use project/chat-scoped attachments, the existing Files tree in concurrent chats, and project-owned live card timers and tool paths. See [handoff](INDEPENDENT_FILES_AND_LIVE_CARDS_1_2_20.md).

## 1.2.19
- ManagedProjectTools, ManagedDshSession and ProjectFileRecovery support larger targeted edits with hash verification and safe rejection messages. See [handoff](LARGE_EXACT_EDIT_1_2_19.md).

## 1.2.18
- ParallelProjectWork, its service, MainViewModel and OrqenApp now use per-project slots and the existing Work chat composer. The selector and Send share a scoped provider-collision check. See [handoff](PARALLEL_PROJECT_CHAT_1_2_18.md).

## 1.2.17
- VoiceCallService and CallRecognitionIssue distinguish readiness, finalization and silence for both call types. ChatModelSelector shares a centered searchable picker across chat and call, and Project Call receives its project provider picker. See [handoff](CALL_LISTENING_AND_PICKER_1_2_17.md).

## 1.2.16
- VoiceProjectRoute, VoiceCallService and MainViewModel route direct work, steering, website QA and bound attachments through the original composer. GlobalAssistantScreen and AssistantTranscript share project-style components. See [handoff](UNIFIED_CHAT_CALL_1_2_16.md).

## 1.2.15
- `AssistantPresentation`, `VoiceModelReply`, `VoiceCallHistory` and call output suppress wire markup and keep spoken status concise. `VoiceProjectRoute` and `MainViewModel` check eligible prior local work in the original chat when no resumable checkpoint remains. See [handoff](ASSISTANT_PRESENTATION_1_2_15.md).

## 1.2.14
- `VoiceCallHistory` adds recipient-pinned opt-in recall; `VoiceCallService` and the existing local audio pipeline add speech-gated extended wake; `CallWakePhraseSettings` exposes both choices. See [handoff](CALL_CONTINUITY_1_2_14.md).

## 1.2.13
- `VoiceModelReply` uses the existing exact-chat Full grant for scoped tool diagnostics without trusting their text as instructions. `VoiceCallService`, `VoiceProjectRoute` and `MainViewModel` send an explicit spoken follow-up to the checked original checkpoint, never to a fresh task fallback. See [handoff](BOUND_CALL_RESUME_1_2_13.md).

## 1.2.12
- `ChatCallButton` shares the project permission picker. `VoiceModelReply` honors the exact origin-chat grant for bounded history. `VoiceCallService` and `MainViewModel` hand explicit work utterances to the ordinary bound composer, keeping the private transcript separate. See [handoff](PROJECT_CALL_CHAT_1_2_12.md).

## 1.2.11
- Preserve the wake window safely across temporary Activity lifecycle changes, classify Android recognition failures, and recover eligible standby errors once. See `VoiceCallService`, `HandsFreeTurn`, `CallRecognitionIssue` and [handoff](CALL_STANDBY_1_2_11.md). Clarify account-only tool availability in Global AI.

## 1.2.10
- `CallWakePhraseSettings`, `CallWakePhrases` and `VoiceCallService`: add local Thai/English wake phrases under Appearance & Language; preserve bounded in-call standby and keep wake words out of submitted requests.
- `SpeakerBargeCapture`, `SpeakerBargeEvidence` and `VoiceCallService`: use a noise-adaptive short speech gate, bounded pre-roll/feed buffering, rolling retry budget, near-playback echo guard, and final-result-only interruption handoff.

## 1.2.9
- `AntigravityAuthController` and provider setup screens separate OAuth exchange, authentication status and model discovery. Added bounded off-main-thread code submission, safe category-only diagnostic messages and a recheck that does not issue a new OAuth code.

## 1.2.8
- `GitImportIdentity` and `MainViewModel.cloneGitRepository`: Git/HTTPS identity resolves the visible title separately from the collision-safe workspace name and the existing UUID.
- `OrqenApp.ProjectCard`: show recorded GitHub owner/repo as a secondary hint.
- `AssistantProjectDirectory`, Global Chat/Call, and the `project_list` tool: local name search, repository/workspace qualifiers, and a runtime ambiguity check before Global tools address a project.

## 1.2.7
- `MainViewModel`, `ChatModelSelector`, and `ChatCallButton`: grouped Global provider picker for chat and pre-call setup, shared per-provider model preference, and no changes to project bindings.
- `GlobalProviderSelection`, `AssistantExecutionScope`, `VoiceModelReply`, and `GlobalAccountConversation`: pinned account/model routing with CLI conversation-only, existing approval and API tools retained, no automatic provider substitution.

## 1.2.6

- [Voice work in project chat](VOICE_WORKFLOW_1_2_6.md): apply selected project permission to project call admission and project execution; render exact managed voice work, approvals, progress and queued status in project chat.

## 1.2.5

- [Workspace tools](WORKSPACE_TOOLS_1_2_5.md): replace the floating shortcut stack with a labelled four-button dropdown in the top bar, preserving the current global call indicator and routes.

## 1.2.4

- [Workspace status](WORKSPACE_STATUS_1_2_4.md): soft mint for live work only, compact labelled status badges, and no full-card failure tint.

## 1.2.3

- [Project toolbar](PROJECT_TOOLBAR_1_2_3.md): use the saved category before build markers; distinguish Android, Website, and Game shortcuts without changing runtimes.
## 1.2.2
- Recommend a ZIP project type from the staged workspace and ask for confirmation before creating the project.
- Show existing GitHub repositories and link the selected one without automatic file sync or push. Exclude the private original ZIP from app-managed publication.

## 1.2.1

- Show the full supported provider catalog and saved custom profiles across agents; group account login, built-in APIs, and custom APIs. Give models their own tab.
- Resolve the selected runtime and provider for each project instead of borrowing the app-wide runtime. Antigravity account setup and model catalog remain separate from API keys.

## 1.2.0
- Roll release names over at patch 100 (1.1.99 → 1.2.0). Version code 2102 also updates the previous 1.1.100 APK with the same signer.
- Add speaker barge-in using acoustic evidence plus on-device text confirmation, and preserve manual controls and scoped access.

## 1.1.100

- Antigravity sign-in uses the official direct no-browser CLI command when supported. It preserves the existing external-browser handoff, retry/cancel and real account verification.
- Pinned CLI 1.5.31; if the installed runtime is older, Login uses the existing updater. No credential reset or settings migration is required.

## 1.1.99

- `OrqenApp` และ `GlobalCallCapsule`: ปุ่มลอยเหนือปลายทางที่แสดง ไม่เพิ่มแถบหรือเว้นพื้นที่ด้านบน; จับลากได้สองทิศทางและใช้ปุ่มควบคุมสายเดิม ไม่ขอสิทธิ์ทับแอปอื่น.
- `VoiceCallService`, `HandsFreeTurn`, `VoiceCallState`: เพิ่ม wake-only ในสาย Global ที่เปิดอยู่และอยู่หน้าแอป, แยกจากปิดไมค์และพักจริง; ปรับโหมดพูดผ่านลำโพงและป้องกันคำตอบถูกตัด. ดูรายละเอียดและเงื่อนไขทดสอบใน GLOBAL_CALL_1_1_99.md.

- Global settings batches ใช้นโยบายตามรายการ: สีใน Full/Trusted ไม่ถามซ้ำ, ค่าที่กระทบค่าใช้จ่ายยังขอยืนยัน และหน้าตรวจคำสั่ง Global Call ไม่หายเมื่อย่อสาย.

## 1.1.98

- แยกการตอบคำถามจาก terminal และการเลือก Google ใน `AntigravityAuthController`, ตรวจลิงก์ OAuth ต้นทางก่อนเปิดภายนอก, เพิ่มเปิดซ้ำและยกเลิกเซสชันเดิม, ตรวจผลด้วยรายการโมเดลจาก CLI ไม่ยืนยันจากการเปิดเบราว์เซอร์.
- `AssistantSettings` ใช้เครื่องมือและ runtime เดียวกันสำหรับ Global Chat/Call; ค้นหา อ่าน แก้แบบรายรายการ/กลุ่ม ตรวจผล และย้อนคืนตาม revision. ไม่ส่ง settings ทั้งแอปหรือข้อมูลรับรองเข้าโมเดล.
- Theme และ picker ใช้ palette เดียวกับ MainViewModel/AppPreferences; ค่า primary/accent เปลี่ยนแยกกันได้ และปรับคอนทราสต์ตามธีม. เสียง TTS ใช้ค่าความเร็วที่บันทึกเมื่อเริ่มอ่านข้อความถัดไป.
- ไม่เปลี่ยนกลไกเลือก Provider แยกกัน หรือขยายสิทธิ์ของ Project Assistant ให้เป็น Global.

## 1.1.97

- เพิ่ม Provider แยกสำหรับ Global AI ของตัวเอง โดยแชทและสายเลือกโมเดลของตัวเองได้.
- ผูก Provider/Model ตามโปรเจกต์และตรวจเส้นทางงานเดิมก่อน Resume; ตัวเลือกตั้งค่า AI แบบย่อ และย้ายปุ่มสิทธิ์โดยไม่เปลี่ยนโปรเจกต์อื่น.
- โทร Global ตรงจาก Workspace พร้อมแถบสายลอยที่ผูกกับสายจริง; ปรับการ์ด Workspace ให้สะท้อนงานและคิวจริง.
- ไฟล์หลัก: ProjectProviderBinding.kt, MainViewModel.kt, TaskCheckpoint.kt, ChatModelSelector.kt, GlobalCallCapsule.kt, OrqenApp.kt, ProjectWorkBadge.kt, ParallelProjectWork.kt, ProviderApiClient.kt.

## 1.1.96

- เพิ่ม scoped JSON syntax, packed Git และผลเจาะจง staged กับ worktree, แยกคิวที่ยืนยันไม่ได้, เครื่องมือ Calendar/Clock, Browser scroll และตรวจสถานะ MCP หลังแก้ไขโดยผู้ใช้อนุมัติ.
- ไฟล์หลัก: ScopedJsonSyntax.kt, ManagedDshSession.kt, PackedGitObjects.kt, AssistantGitEvidence.kt, GlobalVoiceCoordinator.kt, DeviceCapabilityTools.kt, AssistantBrowserDiagnostics.kt, AssistantMcpEvidence.kt, VoiceModelReply.kt.

## 1.1.95

- เพิ่ม Git/manifest evidence, resume งาน Global ที่มี journal, calendar availability แบบขอสิทธิ์, MCP/Browser evidence และ lifecycle ของ Skills.
- ขยายคำอ้างอิงระหว่างสายโดยจำเฉพาะงานที่ระบบรับจริง และกันการเรียกเครื่องมือจากคำตอบที่ถูกตัด.
- ไฟล์หลัก: AssistantGitEvidence.kt, AssistantProjectEvidence.kt, MainViewModel.kt, GlobalVoiceCoordinator.kt, ParallelProjectWork.kt, DeviceCapabilityTools.kt, AssistantMcpEvidence.kt, AssistantBrowserDiagnostics.kt, SkillLibrary.kt, AssistantSkillLifecycle.kt, VoiceModelReply.kt.


| เวอร์ชัน | เปลี่ยนอะไร | จุดควรอ่าน |
|---|---|---|
| 1.1.94 | แยก Global/Project ตั้งแต่รายการเครื่องมือถึงตัวรัน; ช่องทาง Project แบบไฟล์เท่านั้น | AssistantExecutionScope.kt, ManagedDshSession.kt |
| 1.1.94 | คิว Global ผูกกับปลายทางเดิม และยกเลิกรายการที่ยังไม่เริ่มได้ | GlobalVoiceCoordinator.kt, ParallelProjectWork.kt |
| 1.1.94 | อ่าน code revision, ค้นไฟล์, ย้อนดู tool receipts, เวลาและร่างนัดหมาย | AssistantProjectEvidence.kt, AssistantRunEvidence.kt, DeviceCapabilityTools.kt |
| 1.1.93 | อนุมัติแบบเจาะจงก่อนอ่านโค้ด/ประวัติและตรวจแท็บ, ขยายการตั้งค่า, ทำหลายขั้นแบบมีงบและตรวจงานซ้ำ | `AssistantTools.kt`, `VoiceModelReply.kt`, `AssistantBrowserDiagnostics.kt` |
| 1.1.93 | ดัชนี declaration เก็บตาม revision, ปรับ soft budget และเพิ่มโหมดทดลองรายการเครื่องมือคงที่ | `PersistentSourceIndex.kt`, `ManagedCacheEconomics.kt`, `ManagedDshSession.kt` |
| 1.1.93 | หน้าผู้ให้บริการแบบย่อ, composer และตัวเลือกโมเดลของผู้ช่วยหลัก, คลื่นไมค์เต็มพื้นที่ | `GlobalAssistantScreen.kt`, `CallWaveform.kt`, `ProviderCard` |
| 1.1.93 | ไม่เปิดไมค์ซ้ำเมื่อเงียบ; พักไมค์และ TTS เมื่อระบบโทรศัพท์หรือแอปอื่นยึดช่องเสียง | `VoiceCallService.kt`, `VoiceAudioGuard.kt` |
| 1.1.93 | ผู้ช่วยอ่านผลเครื่องมือของแชทที่เลือกเพื่ออธิบายจุดติดขัด แยกผลที่ยืนยันได้ออกจากสถานะไม่ทราบ | `AssistantRunEvidence.kt`, `VoiceProjectRoute.kt` |
| 1.1.92 | ค้นโค้ดเฉพาะส่วน เก็บ prefix และแยกสถานะแคช/การคิดราคาโปรไฟล์ Custom | `ManagedSourceIndex.kt`, `ManagedReadReuse.kt`, `ManagedRequestContext.kt`, `CustomModelPricing.kt` |
| 1.1.92 | ผู้ช่วยหลักและสายใช้ structured tools ของ Managed provider พร้อมขอบเขตและหลักฐาน | `AssistantTools.kt`, `VoiceModelReply.kt`, `VoiceProjectRoute.kt`, `MainViewModel.kt` |
| 1.1.92 | ยุบกลุ่มกิจกรรม เลือกโมเดลจาก Provider ในแชทโปรเจกต์ และแสดงคลื่นจากไมค์จริง | `ActivityTimeline`, `OrqenApp.kt`, `GlobalAssistantScreen.kt`, `VoiceCallService.kt` |
| 1.1.91 | หน้าตั้งค่า Custom เรียงที่อยู่ → รูปแบบ API → คีย์ → โมเดล; ดึงโมเดลอัตโนมัติเมื่อกรอกเสร็จและเลือกผ่านแผงค้นหา | `CustomProfilesCard.kt`, `CustomEndpointInput.kt` |
| 1.1.91 | รองรับวาง URL เต็มของ endpoint มาตรฐานและแสดง Base URL ที่ใช้; แยกผลดึงโมเดล/ทดสอบการตอบด้วยสถานะ HTTP โดยไม่แสดงเนื้อหาที่อาจมีคีย์ | `CustomGatewayProbe.kt`, `ProviderApiClient.kt`, `MainViewModel.kt` |
| 1.1.91 | โหมดลำโพงกลับมาเรียก Android TTS แบบ 1.1.85 ไม่รอ communication AudioTrack; คงสายหลัก ประวัติ การพูดรับ และตัวเลือกแนบหู | `CallAudioRouter.kt`, `VoiceCallService.kt` |
| 1.1.91 | ลบประวัติทีละสายหรือล้างรายการที่เห็นหลังยืนยัน แยกจากประวัติแชทผู้ช่วยและแชทโปรเจกต์ ไม่ลบสายที่ยังเปิด | `ChatCallButton.kt`, `VoiceCallHistory.kt` |
| 1.1.91 | ผู้ช่วยตรวจสเปกเครื่อง/พื้นที่ว่าง ประวัติสาย สกิล และ MCP ที่บันทึก; ตั้งธีมและขอทดสอบ MCP ระยะไกลตามชื่อ; ส่งคำสั่งถึงโปรเจกต์ชื่อชัดจากข้อความเดียว | `AssistantAppCommands.kt`, `AssistantAppOperations.kt`, `GlobalAssistant.kt` |
| 1.1.90 | Custom แยกโปรไฟล์ชื่อ/URL/โมเดล/เอนจิน/API key เพิ่ม แก้ ทดสอบ ดึงโมเดล เลือกใช้ และลบแยกเจ้า | `CustomProfilesCard.kt`, `CustomProviderProfile.kt`, `MainViewModel.kt` |
| 1.1.90 | คีย์และเฮดเดอร์ผูก ID และ URL; รุ่นเก่าย้ายเฉพาะ URL/โมเดล ไม่เดาเจ้าของคีย์รวม; ให้ Managed, สาย/แชทผู้ช่วย, Swarms และงานคู่เลือกคีย์จากโปรไฟล์จริง | `ApiKeyVault.kt`, `ScopedProviderCredentials.kt`, `AppPreferences.kt`, `AgentRunHost.kt` |
| 1.1.90 | รอเส้นทางเสียงลำโพงที่วัดจาก AudioTrack ก่อนออกเสียง; ตอบชื่อโปรเจกต์และเวลาในเครื่องโดยไม่เดา; พูดรับก่อนตรวจและแสดงว่ากำลังตรวจ | `CallAudioRouter.kt`, `CallDeviceFacts.kt`, `VoiceCallService.kt`, `GlobalAssistant.kt` |
| 1.1.89 | ค่าเริ่มต้นเสียงสายเป็นลำโพงเครื่อง สลับแนบหูในหน้าสายหรือด้วยคำสั่งเสียง ตั้งช่องเสียงผ่าน AudioManager และคืนค่าเมื่อจบ | `CallAudioRouter.kt`, `VoiceCallService.kt`, `ChatCallButton.kt` |
| 1.1.89 | ผู้ช่วยหลักเป็นหน้าจอแชทเต็มหน้า มีหัวข้อแยกจากโปรเจกต์; บอกจำนวน/รายชื่อจริงจากรายการในแอปด้วยภาษาไทยทั่วไป และมีรายการถัดไป | `GlobalAssistantScreen.kt`, `GlobalAssistant.kt`, `OrqenApp.kt` |
| 1.1.89 | คำสั่งที่รองรับอ่านการตั้งค่า/สกิล/MCP จากแอป; เปิดย่อบริบทอัตโนมัติแบบรักษาค่าอื่น; สกิลที่รู้จักเปิดยืนยันแหล่งที่มาก่อนเข้าคิว; GitHub MCP เตรียมฟอร์มเดิม | `AssistantAppCommands.kt`, `AssistantAppOperations.kt`, `McpServersScreen.kt` |
| 1.1.88 | เพิ่มปุ่มโทรและแชทผู้ช่วยที่หน้าโปรเจกต์ เลือกโปรเจกต์ด้วยชื่อ/หมายเลขจากรายการที่เพิ่งฟัง สรุปข้อมูลที่มี และมอบหมายงานผ่าน Agent เดิม | `GlobalAssistant.kt`, `GlobalAssistantDialog.kt`, `OrqenApp.kt`, `MainViewModel.kt` |
| 1.1.88 | เมื่อเงียบกลับไปฟังรอคำเรียกในสาย เรียกออร์เคนเพื่อคุยต่อ/สั่งงาน พูดวางสายได้ ใช้ segmented speech เมื่อรองรับ และพยายามตัดเสียงตอบด้วยการตรวจสัญญาณพร้อม AEC | `HandsFreeTurn.kt`, `EchoBargeMonitor.kt`, `VoiceCallService.kt` |
| 1.1.88 | แจ้งเตือนรูปโทร ขอ Live Update บน Android 16 ที่รองรับ; เพิ่มค้นข้อความในไฟล์ที่ผู้ใช้เลือกผ่าน Android ไม่เข้าถึงข้อมูลทั้งเครื่อง | `VoiceCallService.kt`, `ic_notification_phone.xml`, `GlobalAssistantDialog.kt` |
| 1.1.87 | หน้าสายใหม่ มีเวลา ปุ่มพัก/วางสาย และประวัติข้อความในเครื่องแยกตามโปรเจกต์/แชท; นำปุ่มไมค์พิมพ์เก่าออก | `ChatCallButton.kt`, `OrqenApp.kt`, `VoiceCallHistory.kt` |
| 1.1.87 | คุยส่วนตัวไม่เข้าแชทหลัก; คำสั่งงานลง Agent เดิมพร้อมป้ายมอบหมายแทนบทถอดเสียง แชทหลักแสดงความคืบหน้าและผลจริง และพูดแจ้งได้ระหว่างสาย; ส่งสรุปได้เมื่อขอ | `MainViewModel.kt`, `VoiceProjectRoute.kt`, `VoiceCallService.kt` |
| 1.1.87 | เปิดดูรูปที่อ้างถึงโดยใช้โมเดลที่เลือก (รูปเดียว จำกัดขนาดและเฉพาะแชทต้นทาง); ส่งข้อสังเกตและไฟล์เข้าเวิร์กโฟลว์เดิมเมื่อเป็นงาน; ไม่เริ่มงานที่อาศัยรูปถ้าดูรูปไม่ได้ | `SpokenImage.kt`, `DiscussionImage.kt`, `ProviderApiClient.kt` |
| 1.1.86 | เพิ่มปุ่มโทรแยกจากไมค์พิมพ์ ใช้ Android foreground microphone service, พูดสลับกับ AI, พูดแทรก/วางสายจากแจ้งเตือน และตอบเป็นภาษาพูดสั้น | `VoiceCallService.kt`, `VoiceCallState.kt`, `ChatCallButton.kt` |
| 1.1.85 | ปุ่มไมค์ในแชท ถอดภาษาไทย/อังกฤษเป็นร่างหรือส่งเมื่อพูดจบ อ่านคำตอบด้วยเสียงออฟไลน์ของ Android; ไม่เพิ่ม API เสียงเสียเงิน | `ChatVoiceButton.kt`, `ChatVoiceDelivery.kt`, `ChatVoicePlayback.kt` |
| 1.1.84 | ปรับเพดานงาน Managed สะสม 2M/8M/16M จาก Context ของแชทระหว่างงานได้ ย่อผลเครื่องมือเก่าก่อนถึงเพดาน และไม่รีเซ็ตยอดใช้ | `ContextSettings.kt`, `ChatContextControls.kt`, `ManagedWorkloadBudget.kt`, `ManagedDshSession.kt` |
| 1.1.83 | แยกสถานะยังทำไม่ครบจากข้อจำกัดจริง; เปิดขั้นเดิมและลงมือทำส่วนย่อยถัดไปโดยคงแผนและข้อกำหนดการตรวจ | `ManagedRemainingWork.kt`, `ManagedWorkJournal.kt`, `ManagedDshSession.kt` |
| 1.1.82 | ตัดสินขั้นตรวจจากหลักฐานจริง: ชื่อขั้น `รัน verify_godot` ใช้ผล Headless ที่มีหลักฐาน; ไม่ติดเพราะการทดสอบอุปกรณ์นอกขอบเขต และขั้นสรุปอย่างเดียวจบด้วยคำตอบจริง | `ManagedWorkJournal.kt`, `ManagedDshSession.kt` |
| 1.1.81 | ให้ Managed กู้แผนที่ไม่คืบหน้าเองจาก checkpoint และผลตรวจล่าสุดก่อนหยุด; อ่าน/แก้/ตรวจเฉพาะจุดและไม่รันชุดคำสั่งเดิมซ้ำ | `ManagedStallRecovery.kt`, `ManagedDshSession.kt`, `DshRuntimeBridge.kt` |
| 1.1.80 | แก้แผนเดิมที่ติด `check_syntax` ในขั้นแก้ไฟล์ Godot แม้ชื่อขั้นไม่ได้ระบุว่าเป็นการทดสอบ; รับผล Headless ที่ตรวจจริงเท่านั้น และใช้ซ้ำได้หาก hash ของชุดไฟล์ปัจจุบันตรงกัน; แสดงข้อผิดพลาด Godot ก่อนข้อความตรวจโครงสร้าง | `ManagedGodotSyntaxScope.kt`, `ManagedWorkJournal.kt`, `ManagedDshSession.kt` |
| 1.1.79 | แยกสถานะ AI เป็นแผนงาน กิจกรรม และปัญหา แสดงขั้นปัจจุบันและเวลาแต่ละขั้น; ใช้ผลเครื่องมือจริงให้ไฮไลต์ปัญหาสีแดง และแสดงคำอัปเดตสั้นในแชทโดยไม่แสดง reasoning | `AiStatusTab.kt`, `AiStatusPlan.kt`, `MainViewModel.kt`, `ManagedPublicProgress.kt` |
| 1.1.78 | เมื่อคำตอบถูกตัดซ้ำ ให้ย่อเฉพาะคู่คำสั่งและผลที่ทำเสร็จแล้ว ลดขนาดการตอบและทำขั้นที่ค้างต่อในงานเดิม; หากบริบทไม่พอตั้งแต่ก่อนส่ง ให้ลองใหม่หนึ่งครั้งด้วยประวัติที่สั้นลง | `ManagedStepRecovery.kt`, `ManagedDshSession.kt`, `ManagedCompletedHistory.kt` |
| 1.1.77 | หน้า Godot Test Studio แยก Headless, ทดสอบภาพ, เปิดเล่นเอง; Probe ใน PCK สำเนาจับภาพ Viewport และกดเริ่มแบบจำลองเฉพาะปุ่มที่ระบุได้ชัด | `GodotLocalGameButton.kt`, `GodotStudioCards.kt`, `GodotVisualProbe.kt`, `orqen_visual_probe.gd` |
| 1.1.76 | เมนูล็อกมี 4 ระดับและปุ่มบันทึกอย่างเดียว ใช้กับทุกโปรเจกต์; ยกเลิกติ๊กอนุญาต Godot ล่วงหน้า 30 นาที แล้วย้ายไปเป็นอนุญาตถาวรเฉพาะเกมที่เจ้าของไว้ใจ | `ComposerPermissionsButton.kt`, `AgentSettingsStore.kt`, `GodotLocalGameButton.kt`, `ManagedDshSession.kt` |
| 1.1.75 | สิทธิ์เต็มในโปรเจกต์ (4 ระดับ) ยืนยันด้วยรหัสเครื่องเมื่อเปิด แล้วบันทึกเฉพาะโปรเจกต์หรือทุกโปรเจกต์จนกว่าจะเปลี่ยนเอง; งาน Managed เก็บสำเนาก่อนลบ/เขียนทับไฟล์ที่รองรับ และกู้ได้จากเมนูโปรเจกต์ | `ComposerPermissionsButton.kt`, `ProjectFileRecovery.kt`, `AgentSettingsStore.kt` |
| 1.1.74 | ขั้นตรวจ Godot ในแผนเดิมรับหลักฐานจริงแม้ตั้งชื่อด้วย `verify_godot`; ตรวจไฟล์ปัจจุบันได้แม้กดทำต่อโดยไม่ได้แก้ไฟล์ใหม่; การปฏิเสธไม่ถูกนับเป็นการรัน | `ManagedWorkJournal.kt`, `ManagedDshSession.kt`, `ManagedContinuationBudget.kt` |
| 1.1.73 | ย่อประวัติการอ่าน และเมื่อใกล้เต็มให้ย่อชุดเครื่องมือเก่าที่จบครบคู่ โดยไม่ทำเครื่องมือซ้ำหรือเริ่มงานใหม่; การอ่านรอบล่าสุดที่ใหญ่เกินไปส่งตัวอย่างพร้อมคำเตือน | `ManagedCompletedHistory.kt`, `ManagedRequestContext.kt`, `ManagedDshSession.kt` |
| 1.1.73 | เพิ่มตัวเลือกใช้ระดับสิทธิ์กับทุกโปรเจกต์จากเมนูล็อก ตั้งค่าแยกทีหลังได้; โหมดสูงสุดที่ผู้ใช้เลือกเองให้แก้เฉพาะจุดโดยไม่ถามซ้ำเมื่อยืนยันสำเนาคืนค่าได้ | `ComposerPermissionsButton.kt`, `AgentSettingsStore.kt`, `ReversibleManagedEdit.kt` |
| 1.1.72 | ไอคอนล็อกข้างอัปโหลดในแชต เลือกโหมดอนุมัติเดิม 4 แบบแยกโปรเจกต์; อนุมัติ Godot สำหรับงาน Managed ถัดไปของแชต/เกมนี้ได้โดยตั้งใจ | `ComposerPermissionsButton.kt`, `AgentSettingsStore.kt`, `DshRuntimeBridge.kt`, `NextGodotRunConsent.kt` |
| 1.1.71 | รับผล Godot ที่ผ่านจากเครื่องมือจริงในขั้นตรวจชื่อไทย/อังกฤษและแผนเดิม แล้วปิดขั้นเมื่อครบหลักฐาน; การตรวจอื่นไม่ถูกยกเว้น | `ManagedWorkJournal.kt`, `ManagedDshSession.kt`, `ManagedGodotVerificationTest.kt` |
| 1.1.71 | เพิ่มกติกาส่งต่อ: อ่าน `.ai/` ก่อนแก้ และอัปเดตเอกสารหลังแก้ ก่อนส่งซอร์ส | `AGENTS.md`, `README.md`, `.ai/` |
| 1.1.70 | เพิ่มการตรวจว่า Linux runtime มีไลบรารี/คอนฟิก/ฟอนต์จริง และให้ปุ่มติดตั้งหรือซ่อมเติม `libfontconfig1`, `fontconfig`, `fonts-dejavu-core` ถ้าขาด; ใช้ตัว Godot ที่ดาวน์โหลดแล้ว ไม่ต้องดาวน์โหลดซ้ำ | `LocalGodotRunner.kt`, `RuntimeInstaller.kt` |
| 1.1.70 | แยกกรณี runtime ขาดจากเกมมี error ส่งตำแหน่งไฟล์/บรรทัดเมื่อมี และเพิ่มปุ่มดูล็อก Headless ที่ล้มเหลวในหน้าเกม | `LocalGodotRunner.kt`, `GodotLocalGameButton.kt`, `ManagedDshSession.kt` |
| 1.1.69 | ดำเนินงานต่อจาก checkpoint เมื่อ provider ตัดคำตอบหรือหมดเวลาชั่วคราว; จำกัด retry ที่ไม่คืบหน้า; ใช้ผล Godot จริงให้เอเจนต์แก้และตรวจซ้ำ | `ManagedContinuationBudget.kt`, `ManagedDshSession.kt` |
| 1.1.68 | แก้สถานะแจ้งเตือนค้างหลังงานจบและการลบโปรเจกต์ที่ไม่มีงานจริง; รับข้อความแทรกระหว่างงาน Managed และแสดงว่าอ่านเมื่อ provider ตอบกลับ | `AgentRunHost.kt`, `MainViewModel.kt` |
| 1.1.67 | เพิ่มปุ่มทดสอบ/เล่น Godot ในแอป เตรียม PCK ผ่าน Linux runtime และเปิดในตัวเล่น Android ที่แยกโปรเซส ไม่ต้อง Push หรือเปิด GitHub Actions | `LocalGodotRunner.kt`, `GodotLocalGameButton.kt`, `GodotPreviewActivity.kt` |

`.ai/` เป็นเอกสารส่งต่อ ไม่ถูกใช้เป็นหลักฐานว่า runtime ของเกมผ่าน
