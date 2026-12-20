# หลักฐานและรายงาน / Verification

## 1.3.16
- Standalone Kotlin/real Node fixture: used production path/argument preparation for a nested package and actual installed TypeScript and Vitest. Typecheck returned code 0 for valid input, detected intentional TS2322 with code 2 and its file/line, and one actual unit file had one passing test. No Velnox workspace or database was used.
- Android online release assembly and lintVital passed. Release JVM test run: 1,836 tests across 326 suites (zero failures, errors or skips); 8 new Node admission/evidence tests, and 7 Android 16 simulated startup checks. Dispatch tests use a supplied runner callback; the standalone host runs actual Node processes.
- Direct APK: package `com.orqen.harness`, versionCode 2171, ARM64, original pinned signer, verified signature and 16 KB alignment. APK ZIP SHA-256 `c8d9797041089fdd80d8e4579c62f61e25e07bc1e4940eb78ff2f1284938b356`. Verified identical APK after extraction.
- No handset, on-device PRoot invocation, live provider, actual Velnox checkout, dependencies, integration database, CI or deployment verified.

## 1.3.15
- Standalone host: all 12 `ScopedFilesPushTest` cases passed. Uses production repair, Git lock and publisher code, actual local Git, and minimal declarations for unrelated Android and cloud types. The moved checkout restored a committed blob with staged, unstaged and untracked changes untouched; `git fsck --full --no-dangling` and the existing destination review passed. The test left a foreign former path in place and verified it stayed unchanged.
- English and Thai resource XML parsed with identical repair keys and count placeholders.
- Gradle `:app:assembleOnlineRelease :app:testOnlineReleaseUnitTest` passed, including lintVital and ARM64 native compilation. 1,828 tests across 325 suites, no failures, errors or skips. Android 16 startup / workspace integration: 7 simulated cases, including a local repair of the selected parallel workspace with no GitHub login while the other workspace was kept unchanged.
- Direct APK: versionCode 2170, package `com.orqen.harness`, ARM64, original pinned signer, verified signature and 16 KB alignment. APK ZIP verified with byte-identical extraction; SHA-256 `ae1e36aef314e99b7d85a7329e320fbe0a41043f217ff3b4bd4edadd5ec685e6`.
- No physical handset, actual affected checkout, real GitHub account or external push. The repair covers the verified layout, not arbitrary Git corruption.

## 1.3.14
- Host JVM: 17 JUnit cases passed using the actual command parser, managed workspace document/recovery and capability code, and scoped Files publisher with temporary real Git fixtures. Android-facing declarations and the existing publish method's dependencies were isolated (Godot availability and default branch in the host Git fixture); this does not test Android Compose, real providers, a handset, or a live GitHub push.
- YAML fixtures parse valid data; malformed/deep YAML is rejected, and run fields were never executed. Direct request tests cover the reported Thai phrasing, explicit branch mismatch, and rejection of quoted/compound/force requests.
- Full Android release and startup suite: Online Release, lintVital, signed ARM64 APK and the full Gradle suite passed (1824 cases in 325 suites, none failed/skipped). Includes simulated Android 16 startup (6 cases). APK ZIP SHA-256: `f116f184708279306d6cb83eee4bf42f19943b4ef69ef492fd46d2fe08f2519d`.

## 1.3.13
- `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` passed in the cloud workspace: 1818 test cases in 323 classes (0 failures, 0 errors, 0 skips). The run includes all 6 `MainStartupRegressionTest` cases with Robolectric Android 16, not an emulator or physical handset. Release lintVital and ARM64 NDK assembly passed.
- The first release test compile exposed an unsupported Java convenience API in a test fixture. A later complete run found two older test expectations out of step with the existing contracts: a deleted outline returns `unavailable` and no symbols, and verified private SDK installs only skip the prompt with explicit live Full Access. The corrected fixtures exercise both behaviors; no production gate was loosened to pass.
- The direct APK was checked against the pinned existing signer, verified by apksigner, checked for ARM64, matching package/version (2168), zip alignment, and a byte-identical APK after ZIP extraction. APK ZIP SHA-256: `6ff69061fd332f67f23cb1c4d9971d394b8145b35cdb2aa3f56f7a71cc7086f4`.
- Host smoke checks used temporary local Git fixtures, actual Linux JNI moves, HTTP loopback fixtures, Chrome headless preview, and a small Godot scene (120 frames). None substitutes for the owner's Velnox, GitHub account, actual AI/MCP provider or physical device.
- No real Velnox checkout changed; no publish, live workflow, production deploy or phone installation was performed.

## 1.3.12
- Exact Gradle online-release assembly and lintVital passed; 47 focused unit tests passed, including simulated Android 16 startup, layout receipts, note scope, exact edits, search, and completion policy.
- Host Linux used the production JNI operation and managed layout helper on a disposable Git fixture: source absent, destination byte-identical, and actual `git status --short` showed the old path deleted and the new folder untracked. Collision, external links and replacement after review were refused. Auxiliary host project policy/display stubs do not stand in for filesystem operations.
- Android ARM64 native source compiled with NDK Android 28 target; device syscall compatibility and the affected handset session have not been verified.
- No real Velnox checkout was opened for mutation, no restructuring script was executed, and no GitHub push, workflow dispatch, live provider call or production deployment was performed.

## 1.3.11
- Exact online release assembled successfully (including lintVital); 43 focused unit tests passed, with no failures, errors, or skips. The startup suite ran on a simulated Android 16 runtime.
- Five policy tests pass in a standalone Kotlin/JUnit check: first-frame opening height, no incremental opening offsets, real-inset fallback and close, plus existing baseline inset cases. The official Compose 1.7.8 source sets the animation target before it reports progress.
- Four focused push-mode fixtures pass for scope/branch/workflow eligibility and confined workflow discovery. No live workflow was invoked.
- Scoped Git fixture exercises a real Git object and local bare remote. It models the exact PRoot loose-object marker with real files, verifies conversion and rejects mismatched/foreign records; actual handset PRoot behavior has not been measured.
- Manual acceptance: tap the Central Chat composer with a docked keyboard; the field should take its final position once the target is available without moving Home's composer. In Files, verify either mode against an Android repo with a known push trigger. No physical Xiaomi test or real account push/dispatch was performed.

## 1.3.10
- Gradle exact online-release APK assembly and focused tests passed: 19 across Android 16 startup, IME extent, Central Chat tail policy, scoped Files Push and runtime identity.
- Standalone JVM, production `GlobalChatTailPolicy`: 3 tests passed (unchanged history on resize, follow latest only when near the tail, first load).
- Scoped Files Push: a real local Git clone with Orqen's `--no-tags` failed under the original 1.3.9 validator, and 5 focused standalone fixtures passed with the replacement (bare local origin, valid fetch-only upstream, unchanged Git config and continued rejection of unsafe targets). Unrelated Android and cloud components were stubbed in the standalone test.
- Standalone JVM runtime identity fixture: 2 assertions suites passed with the production identity and policy and exact model enums; English and Thai diagnostics XML parsed.
- Manual handset acceptance: open Central AI Chat with a long transcript, show/hide the keyboard near the latest reply and while reading an older one, and confirm the draft and reading position survive both transitions.
- No live GitHub push, physical handset keyboard frame measurement, third-party runtime probe, or real provider calls were performed.

## 1.3.9
- Final Gradle online release assemble and focused suite: 47 passed (startup, terminal ownership/approval, push/build binding and MCP grants).
- Focused JVM fixtures cover separate terminal ownership and stale completion; source-specific final release tests are recorded after assembly.
- No live GitHub publish/dispatch, hosted parallel build, third-party MCP call, or physical Android Terminal was used for verification.

## 1.3.8
- Isolated JVM fixture verified report scoping, symlink rejection, immutable publications, ignoring foreign content and intentional-stop suppression. Full focused release suite evidence is recorded on successful builds.
- No live provider failure, Android handset, or remote GitHub build was used to verify this release.
- Provider navigation, section prioritization, per-project badge state and permission-control placement are covered by focused policies/static checks. Physical UI remains unverified.

## 1.3.7
- Exact release Gradle assemble and focused unit tests: 58 passed. Includes managed package.json/recovery, install approval, Android startup, project mode and Flutter workflow checks.
- Focused standalone checks: 5 Flutter workflow tests and 1 scoped cloud policy persistence/isolation test passed. The pinned pnpm archive was checked against the registry and its host entry point returned the pinned version.
- No real GitHub push, workflow dispatch, production deployment, device installation of pnpm/Node, or Flutter iOS run was performed.

## 1.3.6 — Android dashboard
- Exact release Gradle build and focused release unit tests: 33 passed, including Android startup and dashboard state.
- Isolated JUnit: six dashboard record-routing assertions passed using the production selector and build model, with unrelated build dependencies stubbed. Kotlin PSI and Android resource parsing also checked.
- Isolated local signing fixture: disposable APK/key test verified the resulting signer, not the physical-phone UI, Android Keystore flow, installed-package visibility, or remote workflow.
- No live GitHub Actions, public Git push, or physical handset test was performed.

## 1.3.5 — Android rebuild and signing
- Based on MnsEn2001/orqen main 2acd410f8d49dfa9c590e04e3ac97bd0abac6c8c; no GitHub write or run was initiated for delivery.
- Full Android online ARM64 release assembled; filtered release unit tests **31** with zero failures/errors/skips, including MainStartupRegressionTest, CloudBuildEngineTest, AutoBuildReuseTest, ProjectSigningImportTest. Host JVM independently passed 25 targeted tests with Android resource/game boundary test adapters.
- Tests exercise the fresh Actions attempt (old success rejected), exact default-branch Files Push, a source-failure repair producing one scoped retry commit, unsafe repair paths, and certificate-preserving keystore normalization for disposable PKCS12, JKS and BKS.
- APK com.orqen.harness 1.3.5 (2160) verified with pinned direct signing certificate, APK signature v1/v2/v3 and 16 KiB alignment. APK SHA-256: 70f0be55315f80f1bceb0e58ad3f693bca014fbfdd0d57a2cb84ec4e9ef43de8. ZIP CRC and extracted APK digest verified.
- Not verified on a physical handset or live Actions/account; no real model call, uploaded GitHub Secrets or APK installation. Android keystore formats and OS consent depend on the device. Custom workflows must be configured separately.

## 1.3.4 — Explicit maximum access and direct project work
- Gradle `:app:assembleOnlineRelease :app:testOnlineReleaseUnitTest` filtered voice, Companion, dashboard, startup, Project*, ImeMotion, runtime permission/recovery and source tools, and transcript persistence: BUILD SUCCESSFUL, lint-vital passed. **316 tests**, 0 failures, 0 errors, 0 skipped.
- Maximum access tests cover scoped registry, approval skipping only on explicit full trust, direct exact file edits and verified recovery, multiple files, opaque MCP blocks, maximum access MCP catalogue/revocation. Injected model-exchange tests check direct file edit without approval in Global chat, Global call and Project call. No real model-provider or remote tool calls.
- Signed online ARM64 release package com.orqen.harness 1.3.4 (2159); pinned direct-release certificate, signature schemes v1/v2/v3 and 16 KiB zip alignment matched. APK SHA-256 `515c0c1ac34d2a57e2861b6a7048df0afdb92f46783514a215e5ec38080651bc`; APK ZIP (46318717 bytes) SHA-256 `d9e906fafde47c33ecf09b19831336f5fad0803cc492b65219c02cd578601e64`. ZIP CRC and extracted APK digest verified.
- No physical handset, live provider, external MCP/skill installation, deletion dialog, or sustained app/device responsiveness test; no GitHub push. Validate permission changes in active sessions, actual model tool selection, exact IDs, direct edit versus delegation, attributed message persistence, and owner-only whole-project deletion on device.

## 1.3.3 — Continuous voice interruption and local utilities direct release
- Gradle `:app:assembleOnlineRelease :app:testOnlineReleaseUnitTest` filtered to the full voice package plus Companion, dashboard, global conversation, startup, Project* and ImeMotionTest: BUILD SUCCESSFUL, lint-vital passed. **254 tests**, 0 failures, 0 errors, 0 skipped.
- New tests cover adaptive endpoint continuity, explicit speech-final gating, multi-segment deduplication, bounded arithmetic, Thai land and other units, dates, text/JSON and scoped utility schema. Injected model exchange verifies utility result returned in Global Chat, Global Call and project call. Existing echo, route, permission, workspace and startup tests ran; these are not actual microphone/ASR or model-provider calls.
- Signed online ARM64 release package com.orqen.harness 1.3.3 (2158); pinned direct-release certificate, signature schemes v1/v2/v3 and 16 KiB zip alignment matched. APK SHA-256 `12c014f454c6a93e762289067ca90f1dabe8a80d245c1d78b36c69ea1934d928`; APK ZIP (46301556 bytes) SHA-256 `2332ea286ce9426b3086717756d5a7cfb13c1f39d887c5fbe524f5f90208da5f`. ZIP CRC and extracted APK digest verified.
- No physical handset microphone/AEC, OEM segmented ASR, real provider, FPS or crash-free soak test; no GitHub push. Test overlap while AI is speaking, short and long interruptions, pauses mid-sentence, fast successive turns, muted/background state, speaker/earpiece routes, and real DeepSeek or other selected model tools.

## 1.3.2 — IME motion and input responsiveness direct release
- Gradle `:app:assembleOnlineRelease :app:testOnlineReleaseUnitTest` filtered to Companion, dashboard, global conversation, startup, assistant tools, Project* and ImeMotionTest: BUILD SUCCESSFUL, lint-vital passed. **104 tests**, 0 failures, 0 errors, 0 skipped.
- New tests cover natural navigation height, max(IME, navigation) rather than sum, and continuity across every opening/closing pixel. Code compiled and packaged with Android resources; controller and startup regression tests are not device frame-timing measurements.
- Signed online ARM64 release package com.orqen.harness 1.3.2 (2157); pinned direct-release certificate, signature schemes v1/v2/v3 and 16 KiB zip alignment matched. APK SHA-256 `219541f748ec306d4dc1c5da4999230d20d56d7b5ccab5fe2e89ba737a445614`; APK ZIP (46288222 bytes) SHA-256 `911c7675185092fe7cd4d7676515494a67e91f93134e277d48c7b7bda7b4f4c3`. ZIP CRC and extracted APK digest verified.
- No physical Android handset/keyboard interaction test, live provider test, measured FPS/FrameTimeline trace or GitHub push. User should test Home, Chat, project and concurrent chat with Gboard or their current keyboard, opening and closing repeatedly, typing rapidly into short and long drafts, and switching tabs. Report any remaining jank with device/keyboard and screen.

## 1.3.1 — Companion Dashboard direct release
- Gradle `:app:assembleOnlineRelease :app:testOnlineReleaseUnitTest` filtered to Companion, CompanionDashboardPolicyTest, GlobalAssistantConversationTest, MainStartupRegressionTest, AssistantToolsTest and Project*Test: BUILD SUCCESSFUL, lint-vital passed, **101 tests**, 0 failures/errors/skipped. JDK 17 compile, Java 21 Robolectric JVM, SDK 28/34/36 instrumented artifacts verified. Tests include real local Companion ledger persistence, startup with existing data, timezone/day counting, ID-scoped project status selection, navigation policy, a suspended injected typed-turn runner and duplicate-admission/explicit-stop checks. These are not a real-provider conversation or interaction/screenshot test.
- Both new 31-key English and Thai resources parsed and compiled; assemble includes Compose UI. Full Android Kotlin/Java/native release built, with deprecation warnings only. Existing project UI rails and scoped handlers preserved. No emulator/physical handset visual validation.
- Signed package com.orqen.harness 1.3.1 (2156), online ARM64, minSdk 28; pinned direct-release certificate matched, APK signature v1/v2/v3 and 16 KiB alignment checked. APK SHA-256 `39cb6b9f6aa74c17bd31d51d47578a13b5ae766e6194bc395ecec29f59d7b84b`; APK ZIP (46278286 bytes) SHA-256 `3a11e88183592b316d866d0be197217963227b840566866ae15092a63a77fc5f`. ZIP CRC and extracted APK hash matched.
- No GitHub push, release publication, real-provider test, new Cloud worker or signing key change. The user can verify layout, touch and model behavior on their handset.

## 1.3.0 — Companion source candidate
- Cloned GitHub HEAD `ee78d161ff83b965b985e9254237801e78b98cd7` and compared all Git-tracked files against the previous 1.2.51 Source ZIP: 0 differences. Recovered existing omitted Gradle settings and vault accessor source, not secrets or local state.
- Direct host Kotlin compiler 2.2.21 + JUnit 4.13.2: 13/13 tests passed (`CompanionGoalTest`, `CompanionDispatcherPolicyTest`); production policy/dispatcher and exact queue digest, mock host/ledger. Validates schedule bounds, pre-dispatch claim, receipt-driven state, restart/replay prevention, recurrence, monitoring and numeric structured arguments. No Android runtime or real provider call in these 13 tests.
- Kotlin PSI parsed 18 touched/new Kotlin files without syntax errors; Android manifest and both new locale string XML files parsed. Gradle 8.14 / JDK 17 / Android SDK 36 successfully processed Android resources/manifest, compiled all onlineDebug Kotlin and Java, and produced class JARs. Compilation emitted deprecation warnings, not Kotlin errors. The filtered Gradle unit-test run compiled all test sources and reported 18 passing tests (9 CompanionGoalTest, 4 CompanionDispatcherPolicyTest, 5 AssistantToolsTest), plus 2 suite setup failures: CompanionDispatcherTest could not download the Robolectric SDK 28 instrumented artifact (UnknownHostException); MainStartupRegressionTest required Java 21 for SDK 36, but this build used Java 17. These Android-dependent suites did not execute their test bodies. This is not an all-tests-passed result.
- Handset, live DeepSeek/other models, notifications/reboot, cloud worker and signing are not verified. Source-only delivery; no release publication or signed APK.

### 1.3.0 — Direct Release APK follow-up
- `:app:assembleOnlineRelease :app:testOnlineReleaseUnitTest` (filtered Companion suites, AssistantToolsTest and MainStartupRegressionTest): BUILD SUCCESSFUL, lint-vital passed; 27 tests, 0 failures/errors/skipped. Android SDK 28 and 36 Robolectric jars checked by Maven SHA-512; Java 21 test runtime, JDK 17 build. All source files matched the earlier delivered 1.3.0 ZIP exactly before build.
- com.orqen.harness, version 1.3.0 (2155), arm64-v8a; minSdk 28. Existing pinned certificate verified through project signing script; v1/v2/v3 schemes and 16 KiB ZIP alignment verified. APK SHA-256 `69242b1407f9dab7024814a078132ef90557eda4879b39bac575b24ada7cea60`; APK ZIP (46248805 bytes) SHA-256 `90ee230da50466dc7f846c4017337d22b9061d0ced219743fdac5966fe76e45c`. ZIP CRC and extracted APK hash passed.
- No real handset, live provider or remote deployment test; no GitHub push and no signing key change.

## 1.2.51 — Batch delete, confirmed updates and unborn Git branch
- Host JVM: 30 file/range tests passed. Coverage includes refusal to modify without merge approval, changed/identical/new files, preservation of destination-only content, conflicting types, staging rollback, and protected paths during batch deletion.
- AAPT2 compiled 40 transfer strings in both languages. Android online ARM64 assembly and lint-vital passed. 51 filtered Android release unit tests passed with no failures, errors or skips: EmptyGitCloneTest (6), MainStartupRegressionTest (6), WorkspaceRangeSelectionTest (4), WorkspaceTransferTest (26), WorkspaceUploadTest (9).
- Android API 36 Robolectric verifies the real project-scoped move → review → merge → delete path while a different project remains untouched. Local bare Git fixtures test the empty-clone path and first Commit & Push, including rejection of a missing branch on a nonempty repo. No real GitHub push, credential change or workflow dispatch occurred.
- Signed Orqen 1.2.51 (2154), com.orqen.harness, ARM64, same pinned certificate; checked v1/v2/v3 APK signing, 16 KiB alignment, ZIP CRC and extracted APK hash.
- APK SHA-256: `50b26acb320eb7cf57e382feb820f9a4539313d72a72d025f991b69923cf2f53`. APK ZIP (46,285,162 bytes) SHA-256: `52e78978bcb0867f18cbc20270f1f65248aeed8b0091241bbbb6791e5e9030f0`.
- Not tested on a real handset or live GitHub account. No app data migration. Abrupt process death during file changes remains outside rollback guarantees.

## 1.2.50 — Batch move and range selection
- Host JVM: 22 focused tests passed (transfer and range). Simulated a filesystem with a mutable reported creation time: moved three folders into root despite its timestamp changing; copied two files through staging with injected device/inode identity when the regular file key was unavailable. Replacing a destination with a new directory still failed before any publication. Range tests check either direction, shrinking, skipping reserved entries, and collapsing folder descendants.
- AAPT2 compiled matching English/Thai resources (29 string keys). Android online ARM64 assembly and lint-vital passed; 37 targeted release tests passed (18 WorkspaceTransfer, 4 WorkspaceRangeSelection, 9 WorkspaceUpload, 6 MainStartupRegression; no skipped tests). The real ViewModel entry-point fixture moved two folders and two files to root in the visible project while a different project remained untouched on API 36 Robolectric.
- Signed Orqen 1.2.50 / 2153, com.orqen.harness, ARM64, using the unchanged pinned certificate. Verified v1/v2/v3, 16 KiB APK alignment, ZIP CRC and extracted APK hash.
- APK SHA-256: `93c469dfe2d2bb32d8b42dc54001bf8722a0e6dfadd2f73b63b2815706063bb1`. APK ZIP (46,277,961 bytes) SHA-256: `e545be4ba355875e5f3c529c982145c0997e2752cebd7ac7bd620f10e95d8d79`.
- No physical handset, actual touch/edge-scroll gesture verification, or inspection of the reporter's filesystem; no remote changes, data migration, or extra privileges.

## 1.2.49 — Same-project manual transfer rules
- Host JVM: 14 transfer tests passed. Reproduced the reported generic unavailable failure using a regular Gradle folder in untouched 1.2.48 code. The exact same fixture moved successfully using the patched transfer class. Covered ordinary `.env` / Gradle files, config-named folders, project root, longer paths, exact missing/protected path errors, and preserved ZIP/upload rules.
- Android AAPT2 compiled 26 matching English and Thai entries. Online ARM64 release Kotlin/Java/native assembly and lint-vital passed. Filtered release unit tests: 29 passed (14 WorkspaceTransfer, 9 WorkspaceUpload, 6 MainStartupRegression; no failures, errors, or skips). The API 36 Robolectric entry-point test browses a config-named directory and moves a normal file plus local config file in the visible project while another stays untouched.
- Signed Orqen 1.2.49 (2152), package com.orqen.harness, with the same pinned certificate as 1.2.48. Verified v1/v2/v3 APK signing, 16 KiB alignment, ZIP CRC and byte-for-byte APK hash.
- APK SHA-256: `aa9a3bfc59736cd24de09ddd334cccf6fcacb7548ed4dbc94789a65c6a00df12`. APK ZIP (46,262,262 bytes) SHA-256: `2bef07ac7fb7a108655fc49a77bb4c6b0ea73f550cb7d143eb62de57782664a4`.
- Not verified: install on a real handset, visual interactions, or the reporter's exact on-device file paths. No GitHub writes, AI/tool permission changes or app data migration.
 
## 1.2.48 — Files-tab transfers and project root
- Host JVM: 10 WorkspaceTransfer tests passed against production tree, upload and protected path logic (only unrelated Android attachment types stubbed). Covers moving and copying to root, folder recursion, collisions, symlinks, and ordinary I/O rollback.
- AAPT2 compiled all 22 corresponding English and Thai string resources. Android online release Kotlin/Java/native assembly and lint-vital passed.
- Selected Android release unit tests: 25 passed with zero failures, errors or skips: MainStartupRegressionTest (6), WorkspaceTransferTest (10), WorkspaceUploadTest (9). API 36 Robolectric verifies that the real ViewModel can browse and transfer in the visible project while a different project is busy, and rejects stale root and other-project requests. This is not a handset tap/visual test.
- Direct release: Orqen 1.2.48 (2151), com.orqen.harness, online ARM64, same pinned signer as 1.2.47. Verified APK v1/v2/v3 signature, 16 KiB alignment, archive CRC and extracted APK hash.
- APK SHA-256: `dbe50780e31f87bfdc0f8bb5ff617c30d8f6a4876566444edb3dd0d4d2323058`. APK ZIP SHA-256: `b36b4487fa77ccfaaadc5f1f7821a7c0fd00b52f35ee99bad7eed32c9d0759fc` (46,261,218 bytes).
- Not verified: real handset installation, touch interactions, or recovery after killing the Android process. No GitHub write, external build, or app data migration was performed.

## 1.2.47 — Workspace workflow architecture
- Standalone JVM: 17 tests passed; production workflow routing, shared packaging adapter, toolbar projection and scope comparison, with unrelated Android model types stubbed. Source comparison, shell syntax and Markdown handoff links also checked.
- Android release: Gradle assemble and lint-vital passed. Selected online release unit tests: 81 passed, no failures, errors or skips. Suites: CloudBuildEngineTest (16), CloudBuildSyncTest (14), MainStartupRegressionTest (5), ManagedGodotSyntaxScopeTest (6), ManagedWebsiteEndToEndTest (3), ManagedWorkWorkflowTest (15), ProjectTopBarActionTest (5), WorkspaceBuildLaneTest (11), WorkspaceWorkflowTest (6). Android API 36 startup uses Robolectric, not a physical device.
- The Managed fixture verifies an explicit Android workspace can hand off with an embedded Godot file, and a Website cannot run the Godot executor even if the provider supplies the unauthorized tool call. The workflow matrix tests explicit category, nested roots, game APK exports and adding a future registry entry.
- Direct release: signed Orqen 1.2.47 (2150), package com.orqen.harness, online ARM64, using the unchanged pinned signer. Signature v1/v2/v3, 16 KiB alignment and APK ZIP CRC/extracted hash verified.
- APK SHA-256: `a07097dc1358984db0171ae613767edf52f41c249260d66603a907bb8174d6e3`. APK ZIP (46,230,450 bytes) SHA-256: `2a63ddb551ec88b6f912538bbd92f7ab028731dfcabe84501d0aa607dbb79166`.
- Not verified: physical device install, actual GitHub account/Actions dispatch or repair, browser rendering, and Godot gameplay. No external repo mutation or app data migration was performed. See [Workspace Workflows](../docs/architecture/WORKSPACE_WORKFLOWS.md) for remaining job-store and concurrency work.

## 1.2.46 — Android build recovery and independent lanes
- Standalone JVM: 67 tests passed, including late diagnostic logs, mistaken signing diagnosis on a skipped signer, failed-step-only log recovery, changed GitHub destination, repeated failures, and mixed workspace routing.
- Android online release Gradle assemble and lint-vital passed. Selected Android release unit tests: 68, no errors, failures or skips. Suites: BuildLogParserTest, CloudBuildEngineTest, CloudBuildSyncTest, CloudStepLogArchiveTest, ProjectSigningBootstrapTest, WorkspaceBuildLaneTest, MainStartupRegressionTest. Includes API 36 Robolectric startup smoke test.
- Signed Orqen 1.2.46 (2149), com.orqen.harness, online ARM64, with the unchanged direct-install certificate. Verified Android APK signature v1/v2/v3, 16 KiB alignment, ZIP CRC and byte-identical extracted APK.
- APK SHA-256: `f4c4c02fd71186af0fb1dc10cee911dd3bb76442901f0c2fd7cf65b62f159eb1`. APK ZIP (46,215,194 bytes) SHA-256: `eff8f2539c6ce0f8d50ec9ce47fe5265b9456a0b1a5484eca4630e3cf993b92c`.
- Read-only inspection of the public Stampak job confirms failure during unit tests, skipped signer. Failed-step compiler diagnosis, revised builds and exact APK verification were exercised with deterministic fixtures only. No live GitHub write or rerun, handset installation, gameplay test or website rendering.

## 1.2.45 — Android Actions handoff
- Standalone JVM: 19 selected tests passed across AndroidBuildResumeJournalTest and CloudBuildStoreTest. Compiled the actual journal and storage code with Android-specific boundaries isolated. Includes the reported Thai plan, unrelated project/chat, absence of real edits or inspection, unresolved syntax/compiler errors, explicit device tests, and preservation of local opt-out.
- Android SDK AAPT2 compiled the default and Thai resources. Android online release assemble and lint-vital passed. Selected release unit tests: 57 passed; no failures, errors, or skips. Suites cover AndroidBuildResumeJournal, ManagedWorkWorkflow, CloudBuildStore, CloudBuildSync, ProjectAutoBuildIntent, and MainStartupRegression (Robolectric API 36 with saved project and cloud setup without AI credentials).
- Signed Orqen 1.2.45 / 2148, com.orqen.harness ARM64 online, with the unchanged pinned direct-release certificate. Verified v1/v2/v3 signing, 16 KiB alignment, ZIP CRC and byte-identical extracted APK.
- APK SHA-256: `809c2c9bc66f557690a9fc234634a465cfe05d73740872d52f814922f9773ea7`. APK ZIP (46,206,951 bytes) SHA-256: `d5fabc34329f3fb7c592515b81dd622f96ed5756c755bb492b4cabafe39f770a`.
- No on-device testing, live GitHub push, live Actions dispatch or actual Stampak workspace mutation was performed.

## 1.2.44 — project toolbar and completion recovery
- Standalone JVM JUnit: 30 passed for TaskLifecycle, toolbar evidence and scoped follow-up admission/terminal receipt policy. This compiles the production reducers and BrowserTabState; it is not an Android app build or handset interaction.
- Checked the 11 default and Thai resource keys for matching definitions and no duplicates. Compiled both sets of strings and the GitHub connection logo with AAPT2.
- Android release assemble and lint-vital passed. Selected release unit tests: 63 passed, no failures or skips. Android API 36 Robolectric covered immediate MainViewModel startup with preserved project/chat, upgrade crash counters, recovery after a rotated agent session, and terminal installer callbacks with missing optional data. The test environment used official checksummed Android API 14 and 36 Robolectric fixtures. The Xiaomi return path's package-byte check was also compiled independently against Android API 36.
- Signed com.orqen.harness (Orqen) 1.2.44 / 2147, online ARM64, with the unchanged direct-release certificate SHA-256 7c8ae729930dd91da4eafd14c3e7588153663a09a54234c1d1b232a6bf39ba3a. Verified v1/v2/v3 schemes, 16 KiB alignment, ZIP CRC and byte-identical APK extraction.
- APK SHA-256: `09c50077a5b6bc68e846aa48f5aaa6b7049adda688369533fc4ac7534cd169b0`. Deflated APK ZIP (46203583 bytes) SHA-256: `04e8d72bd21fb9e89617622b70ea992f6b5752017a866aaf325ba7121c85df8d`.
- No real handset, Xiaomi installer interaction, GitHub OAuth screen, GitHub push/Actions run, site rendering, or Godot gameplay verification was performed.

## 1.2.43 — Files push tracking
- Standalone JVM JUnit: 21 passed across FilesPushBuildTrackingTest, CloudBuildSyncTest, and ScopedFilesPushTest. The harness compiled the production tracking, publisher, sync and artifact-validation code with Android-only boundaries isolated. Coverage includes different repos/branches/commits, no workflow write during sync, real local Git fixtures, pending and failed runs, verified artifact publication, and preservation of the preceding APK.
- Final Android release assemble, lint-vital and selected release unit tests passed: 28 total (14 sync, 3 push tracking, 4 scoped Git push, 2 Android API 36 Robolectric startup/update, 5 APK icon). The passive build indicator is covered without marking the work queue busy.
- Signed com.orqen.harness 1.2.43 (2146), online ARM64, with the unchanged direct-release certificate. Verified APK signature schemes v1/v2/v3, 16 KiB alignment, and byte-identical extraction from the deflated APK ZIP. APK SHA-256: 846095633bd1411173e0cf93a9f6a0c9c128bac52183e39b4ec81f5a7810e1ed. APK ZIP (46,182,461 bytes) SHA-256: 51f07d7e06fb11758dac5793797f907b4430458205081484174b6d1214c08047.
- No real GitHub write, workflow dispatch, handset, or install-over was used.

## 1.2.42 — Startup / in-place upgrade hotfix
- Matched the handset's startup trace to the StateFlow collector in the prior release. Inspected the patched release-compiled constructor with javap: the state field is assigned before the runtime observer, and all startup observer groups start at the end of initialization.
- Gradle `:app:testOnlineReleaseUnitTest`: 18 selected tests passed (2 Android API 36 Robolectric startup/upgrade tests, 13 backup tests, 3 commit-message tests). The startup regression used the real release ViewModel factory, verified Main.immediate executes inline, checked that no uncaught coroutine error occurred, and preserved a seeded project, chat and workspace file. The separate test checked that an old crash loop does not block an upgrade and that same-version recovery still works.
- No Xiaomi handset, physical installation, or user-data inspection was performed.
- Android `:app:assembleOnlineRelease -PmanualAppUpdates=true`: BUILD SUCCESSFUL in 10m 38s. APK is `com.orqen.harness` / Orqen 1.2.42 (2145), ARM64, signed using the unchanged direct-release certificate SHA-256 `7c8ae729930dd91da4eafd14c3e7588153663a09a54234c1d1b232a6bf39ba3a`. APK Signature Schemes v1/v2/v3 and 16 KiB alignment verified.
- APK SHA-256: `84c97d317e0ce45a8af68c8b4aaf559b749ff2bf6784efc886b9466b80acad19`. Deflate ZIP: 46,086,174 bytes, SHA-256 `7f37259b6a4ae6962d19a8bf4bb9fab4a06bab8d0b2198cb44e9b80ec81caee4`; ZIP CRC and byte-identical extraction verified.

## 1.2.41 — Commit selection and portable encrypted backup
- All 22 focused tests were rerun successfully against the Android release-compiled Kotlin classes, not just isolated helpers.
- Focused host Git checks: 5 passed, including two real local bare-repository pushes verifying exact automatic and manual commit messages. No live GitHub account was used.
- Backup host JUnit: 13 passed, including password rejection, V1 compatibility, V2 files/settings identities and credential exclusion, corruption/write failure behavior, and byte-identical restoration of a streamed 40 MiB asset.
- Android API 34 Robolectric: 4 passed, including encrypted transfer between two app-data contexts, preserved project provider/MCP settings, keys re-encrypted under a distinct destination test key, skill/chat/workspace files, and real SQLite operation history. Native Android Keystore, physical install-over, provider login, and Compose handset interaction were not tested.
- Android `:app:assembleOnlineRelease -PmanualAppUpdates=true`: BUILD SUCCESSFUL in 13m 59s (54 tasks). Verified package `com.orqen.harness`, label Orqen, 1.2.41 (2144), ARM64, 16 KiB alignment, APK signature schemes v1/v2/v3 and the unchanged 1.2.39–1.2.40 certificate SHA-256 `7c8ae729930dd91da4eafd14c3e7588153663a09a54234c1d1b232a6bf39ba3a`.
- APK SHA-256 `d1036d50a8bafb4f4e66ce127106e5ee9bd110288fe9800f0c57fffbce6dba97`. Deflated APK ZIP is 46,086,416 bytes, SHA-256 `983e965262f2dc03540fe24f30c8cf5a2be9b6f52faa75de718cc6e3a322d4cf`; ZIP integrity and byte-identical extraction verified.

## 1.2.40 — Managed recovery, fourth AI Status tab and Activity timing
- Focused host JUnit against the compiled app: 17 tests passed, covering actual staged local edit/recheck in a Managed flow using provider fixtures, recovery policy and snapshots, and UI data/real tool timestamps. No provider traffic or handset test was involved.
- Full Android :app:assembleOnlineRelease with manual self-updates: BUILD SUCCESSFUL in 3m 46s. The earlier Kotlin JVM method-size failure was fixed by separating the provider loop, serial tool dispatcher and workspace action execution without relaxing approval or verification.
- Signed the direct app with the recovered 1.2.39 signer. Verified package com.orqen.harness (1.2.40, versionCode 2143), Orqen label, ARM64, 16 KiB alignment, and signatures v1, v2 and v3.
- Certificate SHA-256 7c8ae729930dd91da4eafd14c3e7588153663a09a54234c1d1b232a6bf39ba3a.
- APK ZIP SHA-256 9d9ee09b132ae2b61b87c35de60d4e2ca18290a1dc6188022c461cb0cfbef762, 46,094,304 bytes. Archive CRC and byte-identical extraction verified.
- An actual handset install/update, Compose UI interaction, live provider and GitHub Actions were not tested.

## 1.2.39 — Signed direct main APK
- Used the exact independently built 1.2.39 ARM64 application; no app logic was changed in this signing repack. Android full build and 29 focused tests are documented below.
- Restored the private signing backup from persistent owner storage into a fresh directory, verified the archived content hash, and used that restored copy to sign. Tested the ignore patterns with Git in an isolated repository.
- Verified app label Orqen, package com.orqen.harness, version 1.2.39 (2142), ARM64, 16 KiB APK ZIP alignment, and APK signatures v1, v2 and v3. The new signer SHA-256 is 7c8ae729930dd91da4eafd14c3e7588153663a09a54234c1d1b232a6bf39ba3a.
- APK SHA-256: 277f860c446b096b7943fc10b361cf2aebd38752c3e7a1c608348d496c2e9251; APK ZIP SHA-256 d779f3ef7c5468f4fb3a57cd017c3b52053b489916615542491ad05b20fbbbab, 46,078,198 bytes. Archive CRC and byte-for-byte matching extracted APK verified.
- Install as a new signing lineage after backing up the old installation. Physical device installation, live GitHub and provider checks were not performed in this signing pass.

## 1.2.39 — Project workflows, repository setup, queue settlement, plan-first
- Focused host JVM: 27 tests passed across repository prompt scoping (6), actual local Git link without upload (3), workflow selection (9), queue ownership/terminal matching (4) and Managed plan-first gating (5). Host harness used production helpers and the relevant original model declarations. Kotlin syntax and AAPT2 English/Thai resources checked.
- Two additional Managed flow tests passed against the assembled app's Kotlin classes (29 total). The test used canned provider/tool replies and verified the file in a real temporary workspace: premature mutation did not write, a displayed plan and started step unlocked exactly one write, and a read-only question did not require a plan.
- Android toolbar/UI tests were not run. No live GitHub account, GitHub Actions, provider sessions, physical handset, or installation test was performed.
- Android `:app:assembleOnlineRelease -PmanualAppUpdates=true`: BUILD SUCCESSFUL in 12m 24s.
- Verified an unsigned ARM64 package, `com.orqen.harness` 1.2.39 (2142), after the full Android build. Unsigned APK SHA-256: `ee9ffd4b07148aee731bfe75ce787dfda0f5cc458033aa1fc7b5d1b1591f4bc9`.
- No APK ZIP delivered: the existing 1.2.38 release signing key was not accessible. No replacement key or preview was produced. An installation-compatible build must match SHA-256 certificate fingerprint `ee95aa8f667ec860588030556ccd240c24633bb9b9017afc41ebfda37e79d1b1`.

## 1.2.38 — Workspace import and GitHub account UX
- Focused JVM JUnit: 18 upload/ZIP tests, using production runtime source and the original model/protection declarations on the host; 2 project account filter JUnit tests. Real temporary directories and ZIP inputs covered collision choices, protected entries, merge, cancellation, and stale approval.
- Kotlin PSI parsed 10 changed Kotlin files without errors. AAPT2 compiled the new Thai/English resource files and GitHub vector.
- Physical Android picker, disk use with a full 10 GiB import, install-over on a handset, and live GitHub account/repository tests were not run.
- Android: `:app:assembleOnlineRelease -PmanualAppUpdates=true` — BUILD SUCCESSFUL in 17m 8s.
- Verified package `com.orqen.harness`, name Orqen, 1.2.38 (2141), ARM64. Android v1/v2/v3 and 16 KiB alignment, ZIP CRC, and byte-identical APK extraction verified.
- Signing certificate matches the 1.2.37 (2140) main build: `ee95aa8f667ec860588030556ccd240c24633bb9b9017afc41ebfda37e79d1b1`. Preview and pre-rotation installs use different signatures.
- APK ZIP: 46,065,708 bytes, SHA-256 `099a61554f36958b5524b54053f008657015d8722a8c20f6434a863fab80e4b3`.

## 1.2.37 — Orqen main app, new signing lineage

- Source: corrected 1.2.37, app label Orqen, package id `com.orqen.harness`; version 1.2.37 (2140), ARM64.
- Android: `:app:assembleOnlineRelease -PmanualAppUpdates=true` — BUILD SUCCESSFUL in 4m 32s. No source substitution or Preview package used. Manual update mode disables only Orqen's own upstream updater, not project GitHub Actions.
- APK Signature Schemes v1/v2/v3, 16 KiB alignment and signing fingerprint verified. ZIP CRC and byte-for-byte extracted APK verified.
- New signing certificate SHA-256: `ee95aa8f667ec860588030556ccd240c24633bb9b9017afc41ebfda37e79d1b1`. This new certificate differs from both previous main and Preview builds.
- APK SHA-256: `3c56574ed664e20d71de49a7eb4fab68b1aa8648bb542d972d5f91252dae00b3`. APK ZIP SHA-256: `82064c0f3565aebe7cd94ae557e17cfcbbd9c6bf20eb3dd57f6bdde5fd944aec`, 46,020,608 bytes.
- No full unit-test suite, physical handset, install-over or live Actions test for this repackage. The first install into this signing lineage is a clean install; back up existing app-local data before uninstalling. Future upgrades require this same certificate.

## 1.2.37 Android build correction
- Full Android compilation reached the Kotlin compiler and exposed a misplaced guard in MainViewModel. Fixed its placement; the subsequent Android Preview build passed Kotlin and Java compilation. The parallel-install package uses a separate application ID and signing key, not the release signer.

## 1.2.37 source candidate
- Base: 1.2.36 Source ZIP SHA-256 46a3f2f25f21b28f8de3bb21bf70f6e0276edca7f8831daa7007e992875d27dc.
- Focused JVM: Kotlin 2.2.20/JUnit, 9 tests passed (real disk fixtures for Android, Godot and web, mixed-root isolation, and turn evidence). Host harness used unchanged dependency declarations extracted from the application. Kotlin PSI parsed the 10 changed application/test Kotlin files with zero syntax errors; this is not an Android compilation.
- Gradle: attempted :app:testOnlineReleaseUnitTest :app:assembleOnlineRelease --continue; wrapper download failed with Network is unreachable before compilation. No SDK or original signer available in this environment. No APK, live GitHub Actions, handset or install-over verification. No remote publications.

## 1.2.36 source candidate
- Base: 1.2.35 Source ZIP SHA-256 6d51f7232e29f8f98ff4cacc45341f0bddf88d5c02e9007c0603b4d44c2df008.
- Focused verification: Kotlin 2.2.20/JUnit ran 3 account-policy tests (all passed). A desktop GitHub CLI 2.46.0 fixture switched in both directions between two dummy credentials, retained both credentials and rejected an unknown account without selecting it. No real credentials, login or network activity was used in the fixture. Kotlin compiler parser checked 8 changed Kotlin files with zero syntax errors; this is not full Android compilation.
- Full build: attempted Gradle test and assemble targets, but the Gradle wrapper download failed (network unreachable). Android SDK and original signing key were unavailable. No APK was created or substituted. No mobile UI, OAuth flow, real repo, GitHub Actions, or install-over test was run.

## 1.2.35 — Managed plan continuation

- Base: 1.2.34 Source ZIP, SHA-256 657a8ae9d77159e8973176c73e97d94e34d94d168637bd4a24dde09c7cbcf3fd.
- Automated: `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` passed. 1549 tests, 0 failures, 0 errors, 0 skipped.
- Regression: a persisted opening audit in Thai resumes from actual text reads, closes the omitted transition, and proceeds to the next original step. The Managed-session fixture uses a verifier attestation stub, not the Godot engine or a live model. Repeat reads, failed/metadata-only reads, mixed edit steps and explicit tests do not satisfy the opening recovery.
- APK: package com.orqen.harness, version 1.2.35 (2137), ARM64, 16 KiB ZIP alignment and original signing certificate checked. Signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 8ca25618cadaa1f1c93340f805f5809b38b285df6273a2d52ce90f269c7c9b21.
- APK ZIP: 46,003,654 bytes, SHA-256 d2860c3660d7a4732e185a1f701ac1ef4a25da6917368d1ea4cdea3c842e3431. ZIP integrity and byte-identical APK extraction verified.
- Not verified: on-device install-over, live provider, original task on user's device, actual Kyzer Pixel source or assets, Godot engine execution, gameplay and rendering. No remote publication.

## 1.2.34 — Continuous Managed Work
- **Base:** 1.2.33 Source ZIP SHA-256 507bdec8e2388222255fc03af2e87457a922ce2d83fdac704d68d2c3f6adb702.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` passed. 1546 tests, zero failures/errors/skips. Simulated work crossed the former lifetime ceiling and finished with no writes replayed; tests covered changed compaction watermarks, prolonged cooldown, same-exchange 429 retry and user Stop. A loopback HTTP integration exercised real response-header parsing and distinguished temporary throttling from a structured account-quota error without leaking the response body.
- **APK:** com.orqen.harness 1.2.34 (2136), ARM64, 16 KiB alignment and original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f verified. APK SHA-256 754ea31e71b27b31f221f8ee3e09002efdcc3f6f76ddbdfc2b3e638cb7bf1982.
- **APK ZIP:** 46,086,867 bytes; SHA-256 b0bb2360a5ebf8f89c17c2c5f176dccc725674dc71bbf84886e19791266cf9b8. Integrity and byte-identical extraction verified.
- **Not verified:** live provider behavior, user's original run/checkpoint, physical Android, install-over, or Android process loss. No remote publication.

## 1.2.33 — Folder upload into a project directory
- **Base:** 1.2.32 Source ZIP SHA-256 4881d7250902dd6c82d12267e5a968a8a72ddd76b92e64763d70188f13fd4073.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` passed. 1543 tests, zero failures/errors/skips. A Robolectric Android document-tree result passed through a fixture content provider into the selected project subfolder. JVM tests cover hierarchy/binary content, collision suffix, rejection of protected and out-of-workspace destinations, and cancellation before publication.
- **APK:** com.orqen.harness 1.2.33 (2135), ARM64, 16 KiB alignment and original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f verified. APK SHA-256 ba30323b881b865db8f178c228ef22040d96d990e634c008f95428e0d401126e.
- **APK ZIP:** 46,086,060 bytes; SHA-256 995cf52cc458a3663312b2ecd8ecb4e63452caafb5825fefc085684068856c6c. Integrity and byte-identical extraction verified.
- **Not verified:** actual Android UI taps, OEM document-picker behavior, handset install-over, physical 10 GiB transfer, or import of the user's own assets. No remote publication.

## 1.2.32 — Large asset ZIP and folder import
- **Base:** 1.2.31 Source ZIP SHA-256 f5b967cc5fb88d31d58bbbfb9ca8edf085aa91b3d944263a1b82ee6ce51001c0.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` passed. 1539 tests, zero failures/errors/skips. Tests streamed and extracted a real 161 MiB stored asset, listed and extracted a small entry at a ZIP64 offset from a logically 10 GiB sparse fixture, exercised Managed extraction without Python, and checked unsafe paths, cancellation, and nested folder copy.
- **APK:** com.orqen.harness 1.2.32 (2134), ARM64, 16 KiB alignment verified; original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 238fc0647e226f16512cb9644af82137d94e908f14f5b2b7be9af3311281d212.
- **APK ZIP:** 45,984,314 bytes; SHA-256 3811792aa443aef2d464f5581a1e1818bcf907832702b1618765b2ffae8bc3cf. Integrity and byte-identical extraction verified.
- **Not verified:** physical Android ZIP64/Saf picker, full 10 GiB payload transfer or extraction, handset install-over, the user's actual asset archive, or gameplay. The 10 GiB fixture is sparse; only its small selected payload was extracted. No remote publication.

## 1.2.31 — Scoped project MCP access
- **Base:** 1.2.30 Source ZIP SHA-256 6b79acc3b983e5e59b052e4affb94c87fda350f6d657635efbe9da0a8c7cfa9d.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` passed. 1533 tests, zero failures/errors/skips. Tests cover cross-project and agent isolation, revocation, changed endpoint, and Managed tool discovery with no call to an unchecked server. Two independent Node fixtures validate bounded MCP dispatch and no replay.
- **APK:** com.orqen.harness 1.2.31 (2133), ARM64, 16 KiB alignment verified; original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 bfac4af715f9fd32eb09076ad4080d3a67b76aab88599ee6ffbd24dc31ef9dda.
- **APK ZIP:** 45,967,037 bytes; SHA-256 7b92880d090b962b44b12a4977697b37f505cd4ea3b34e3b013077eb25c438e3. Integrity and byte-identical extraction verified.
- **Not verified:** live Google/Claude login, real model proposal quality or tools on Android, install-over, multi-project account work, provider billing or a real MCP service. Does not claim universal tool parity or concurrent/off-screen account support. No remote publication.

## 1.2.30 — Account tool transport and same-task follow-up
- **Base:** 1.2.29 Source ZIP SHA-256 014198f0ad6bab78660c348075574c252d0fec5cb32f5a0ec40436f06ea5a7dc.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` passed. 1530 tests, zero failures/errors/skips. A scripted Antigravity model used the real Managed executor to read and edit a fixture, accepted a same-run follow-up with a confirmed read receipt, and did not repeat the prior edit. Unknown, malformed, or unadvertised tools did not become callable. Tests checked that native Antigravity tools stay disabled and that MCP calls require an exact approved HTTPS binding. Node fetch fixtures also passed 2 checks for dispatch, no replay and no blob disclosure.
- **APK:** com.orqen.harness 1.2.30 (2132), ARM64, 16 KiB alignment verified; original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 56833d55cf701dfb1a63524948e367575617be3afcadf7091c21a8a56e4529f1.
- **APK ZIP:** 45,950,821 bytes; SHA-256 f27a63e925690d96dc26d71f9122a63f78fecb3e4a383657a149a39007e04132. Integrity and byte-identical extraction verified.
- **Not verified:** live Google/Claude login, real model proposal quality or tools on Android, install-over, multi-project account work, provider billing or a real MCP service. Does not claim universal tool parity or concurrent/off-screen account support. No remote publication.

## 1.2.29 — Maximum access and scoped project evidence
- **Base:** 1.2.28 Source ZIP SHA-256 298c194b4060b30429c22ff37285039be2a973d2fb957d33424670d169912525.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` passed. 1524 tests, zero failures, errors or skips. Scripted provider exchanges cover filtered code search in project call, Global chat, Global call and discarded results after workspace change; local recovery test verifies deletion and restoration from the private copy.
- **APK:** com.orqen.harness 1.2.29 (2131), ARM64, 16 KiB alignment verified; original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 5fcaa1de046bb9d108efebff61fcab77eb661f3c074643aa4451d3a47db97816.
- **APK ZIP:** 45,938,578 bytes; SHA-256 4f2d0cbbe8af414922da505a4729cbeac2ff5501b5be5817ce12ee68470ade62. ZIP integrity and byte-identical extraction verified.
- **Not verified:** exact project/account, live OpenCode Go or DeepSeek request, Android handset, install-over, or GitHub deletion. No remote publication and no project was accessed or modified during the fixture tests. Some operations still require review or are intentionally unavailable; no blanket unattended access.

## 1.2.28 — Latest project provider selection
- **Base:** 1.2.27 Source ZIP SHA-256 3fcd2d6481cb12f3c750f2670ad38f74719b3e916d61f4a041752721945a9e03.
- **Automated:** :app:testOnlineReleaseUnitTest :app:assembleOnlineRelease completed. 1518 tests passed; zero failures, errors or skips. Tests cover deferred project provider activation, explicit choice precedence, and managed checkpoint repinning without native-session reuse.
- **APK:** com.orqen.harness 1.2.28 (2130), ARM64, verified 16 KiB alignment and original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 4467df2780de0d8273cda8cb89ef12e85af317f31cd4f840ccbbceaed5530986.
- **APK ZIP:** 45,933,296 bytes; SHA-256 34b7f759d618093d40d197000941eeda7c54d401b87864f22f3c2af00f4ee0a1; extracted APK equals the signed APK.
- **Not verified:** physical Android picker/installation, live provider requests, the user's exact chat and its interrupted task. No remote publication.

## 1.2.27 — Scoped Files Push
- **Base:** 1.2.26 Source ZIP SHA-256 95cdea1a4bd35c7e6e8de4610c71f828694b36dcdb1a19aa97a59f71f3883612.
- **Automated:** :app:testOnlineReleaseUnitTest :app:assembleOnlineRelease completed. 1515 tests passed; zero failures, errors or skips. New fake-runner tests cover target isolation, confirmation invalidation, unsafe Git metadata/config and private attachment staging.
- **APK:** com.orqen.harness 1.2.27 (2129), ARM64, verified 16 KiB alignment and original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 799a0b139f4ed6500eddbce95dd0b5f681b82e5662927ad775a183a8c41216f5.
- **APK ZIP:** 45,930,736 bytes; SHA-256 9ebe0731407783df058ef712dfb92f02d010c99de5d0d02f3233055204a6817e; extracted APK equals the signed APK.
- **Not verified:** physical Android UI/install-over, live GitHub login/commit/push and CI, runtime behavior on the user's project. No remote publication.

## 1.2.26 — Pinned Resume and individual project notices
- **Base:** 1.2.25 Source ZIP SHA-256 6714fbcd236da0d3ff8a3b2091e996730fc6121778969de5f1ec13ff94c4ca4c.
- **Automated:** :app:testOnlineReleaseUnitTest :app:assembleOnlineRelease completed. 1511 tests passed; zero failures, errors or skips. Tests cover saved provider/model restore, rejection of mismatched destination, legacy restrictions and independent notification ownership/finishing.
- **APK:** com.orqen.harness 1.2.26 (2128), ARM64, verified 16 KiB alignment and original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 435aad6ecc5355612b7c028f84d28a807946871f1fe9e73fe2569b45dc966d34.
- **APK ZIP:** 45,908,483 bytes; SHA-256 3e841f823a79cc1128b2d811c359a67fb265c6a245f63b5edc0d20c45c27ab4d; extracted APK equals the signed APK.
- **Not verified:** physical Android placement or notification/Stop actions, install-over, live provider/account requests. No remote publication.

## 1.2.25 — Saved work and Resume
- **Base:** 1.2.24 Source ZIP SHA-256 7f69ec0402dc52e29cdc85c825c1cf9636054e79dc60854ba8c6998c8c5184dd.
- **Automated:** :app:testOnlineReleaseUnitTest :app:assembleOnlineRelease completed. 1506 tests passed, zero failures, errors or skips. Tests cover owner pause persistence, explicit admission after the automatic budget, retained task data and no model replay for live/cancelled/build-stage work.
- **APK:** com.orqen.harness 1.2.25 (2127), ARM64, verified 16 KiB alignment and original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 dc84521a9ec73c619751d37f0cf997be61e68c2f6c619da1d584c6ff079ce4a2.
- **APK ZIP:** 45,900,762 bytes; SHA-256 22138da027f0e78f0b9092461824dc93c8f9d35590736c4e4db71e496df3e579; extracted APK equals the signed APK.
- **Not verified:** physical Android UI, process-reclaim/notification stop, install-over, live provider retries and secondary-to-primary handoff on a handset. No remote publication.

## 1.2.24 — One project card with live work
- **Base:** exact 1.2.23 Source ZIP SHA-256 33ee6996804274b038ad207715886422da52e6de1b8afc6f6a3e720e229a87ad.
- **Automated:** :app:testOnlineReleaseUnitTest :app:assembleOnlineRelease completed. 1503 tests passed, zero failures, errors or skips. Regression coverage includes provider phase/active tool details, build stage and timer ownership, and cloud synchronization warning.
- **APK:** com.orqen.harness 1.2.24 (2126), ARM64, verified 16 KiB alignment and original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 2036650d727d3abf2a58ea021877b27154286f11e1c41c252a6257a68115ab61.
- **APK ZIP:** 45,902,614 bytes; SHA-256 62a8ea3211eb843a454175d449911a6c54fed2e825b81c3a81965827e70e556c; extracted APK equals the signed APK.
- **Not verified:** physical Android layout, live provider updates, real local or GitHub APK builds launched from the app, install-over. No remote publication.

## 1.2.23 — Workspace creation and import during ongoing work
- **Base:** shipped 1.2.22 checkout at `7fef3eb0f1a1e9d17775ea9b5a9ab6b8ce25cf36`.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` completed. 1500 tests passed, zero failures, errors or skips. New tests exercise separate workspace directory reservations, slug conflicts at publication, invalid paths/symlinked parent rejection, and import admission in a simulated busy app state.
- **APK:** `com.orqen.harness` 1.2.23 (2125), ARM64. Verified 16 KiB alignment and original signing certificate SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`. APK SHA-256 `c570bcd8670346a764585241235e97cae0d41ead3f7506c3b93097ecedd5957f`.
- **APK ZIP:** 45,897,320 bytes, SHA-256 `929b0232fe6350eb75394b2417bb5896f4b61f96e9685c0e84d1357a71915c72`; extracted APK matches signed original.
- **Not verified:** physical Android, install-over, real GitHub sign-in/clone during a run, and live provider concurrency. No remote publication.

## 1.2.22 — Godot verification and saved plan evidence
- **Base:** exact shipped 1.2.21 Source ZIP SHA-256 `917e0b84be785fc1ec223c6037dc714e698eb1dd3775277a2d881b1e8b3aaaf5`.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` completed. 1497 tests passed, zero failures, errors or skips. New tests simulate typed headless evidence for a legacy blocked verifier step, require separate proof for independent syntax/gameplay checks, and distinguish verified reporting writes from headless proof and no-op writes.
- **APK:** `com.orqen.harness` 1.2.22 (2124), ARM64. Verified 16 KiB alignment and original signing certificate SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`. APK SHA-256 `f698f1beff5c3eb54ef156ce388e70baf58b703820cafcc76bc58d66118b72d1`.
- **APK ZIP:** 45,899,414 bytes, SHA-256 `893fa7059420bc172fbf5f4825cfc2171ff887981f73b6bbd0b84c53fea70d23`; extracted APK matches signed original.
- **Not verified:** physical Android, install-over, live provider, or a resumed run on the user's actual Godot project. No gameplay, device rendering, or APK validation for that game. No remote publication.

## 1.2.21 — Shared workspace navigation and evidence-based continuation badges
- **Base:** exact shipped 1.2.20 Source ZIP SHA-256 `7284dae928767babc2cb16e98330925bdcaa5d148555877b35afa06d528306aa`.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` completed. 1494 tests passed, zero failures, errors or skips. Regression coverage checks owner-scoped workspace status and tool handoff, supersession by the newest checkpoint, and no unfinished badges for stale errors without actual pending plan steps.
- **APK:** `com.orqen.harness` 1.2.21 (2123), ARM64, 16 KiB ZIP alignment and original signer `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f` verified. APK SHA-256 `9e815f883f4e3cbb805d965262e0d4120eb79f0b9d3e6de32a10dcc54fcd7317`.
- **APK ZIP:** 45,895,083 bytes; SHA-256 `6f2d1097f1bf0358e8c673f5110c7918a88c3f78d8fa80740dd022297a6efd38`; extracted APK matches signed original.
- **Not verified:** physical Android layout, handoff UX, install-over or live provider runs. Shared native runtime tools still require an idle lane. No remote publication.

## 1.2.20 — Independent project files, attachments and live cards
- **Base:** exact shipped 1.2.19 Source ZIP SHA-256 `2061447d0128a8b9b652bb34ab53e2c210080ee28c2c6a2776546afbf167c5a9`.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` completed. 1492 tests passed, zero failures, errors or skips. Added coverage for two roots with identical relative paths, traversal and symlink rejection, exact chat/size of local attachments, and stale/wrong-owner tool evidence on live project cards. The existing fake-provider concurrent run and shared-provider confirmation tests also ran.
- **APK:** `com.orqen.harness` 1.2.20 (2122), ARM64, verified 16 KiB ZIP alignment and original signer `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`. APK SHA-256 `a4b82068f8f3665917283fb504903a309941a9c3265abdb9b7faaee85b026498`.
- **APK ZIP:** 45,868,134 bytes, SHA-256 `122787f86575cdcc17f192876dc7e6cfc03061bc60f37c021a21bc8f59cd23a6`; extracted APK matches signed original.
- **Not verified:** physical Android navigation/attachment picker and camera, UI animation, install-over, or live provider execution. The concurrent Files tab browses and previews; main-only actions are not claimed to be supported there. No remote publication.

## 1.2.19 — bounded exact edits to larger source
- **Base:** shipped 1.2.18 Source ZIP SHA-256 `999d4d26b909898a506f474408723495f6793b64c5ba6b97e19a511e7711b803`.
- **Automated:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` completed. 1489 tests passed; zero failures, errors or skips. A synthetic ~191 KiB TSX fixture was read by range, edited locally, verified by hash and restored as a separate backup copy. Tests cover stale and repeated anchors, size limits, unchanged overwrite/config limits, UTF-8 and symlink rejection.
- **APK:** `com.orqen.harness` 1.2.19 (2121), ARM64, 16 KiB ZIP alignment. Signing certificate SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f` matches 1.2.18. APK SHA-256 `72189e7b2904e4a49201d78dae4afafb005b9b6bd9cefc145ca11b7788b02f8a`.
- **APK ZIP:** 45,847,768 bytes; SHA-256 `0907614f36bdf9e6e71a1b2080ec4d42730a294cae48f0175ae0aeb143e54ff7`; extracted APK compared byte-for-byte.
- **Not verified:** physical Android or live model behavior. The actual DropWay source was not available and was not changed or built. The fixture does not verify DropWay lint, type-check, or runtime behavior. No remote publication.

## 1.2.18 — parallel project composer and provider-sharing confirmation
- **Base:** exact Orqen 1.2.17 Source ZIP SHA-256 `4608dba2666f2028a2ec3f47544af4536c8fbe37fcde55bc977b7ccf01077806`.
- **Automated:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` completed. 1485 tests passed, zero failures, errors or skips. The reservation regression checks different/same providers, stale and exact confirmation, full capacity, and freeing a lane independently. The confirmation regression checks the exact destination and covered run identities. Existing fake-provider integration executes two Managed sessions concurrently and verifies isolation of writes and model/key/session routing.
- **APK verified:** `com.orqen.harness` 1.2.18 (2120), ARM64, 16 KiB ZIP alignment. Signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f` matches the previous APK. APK SHA-256 `04742d5925665594d22be62480b791503528a20f1616c334f014cd5a7981270f`.
- **APK ZIP:** 45,846,932 bytes, SHA-256 `8e272300789c99dee127f28be36a1dd7aeb236bf8670a7ab541a5b820b9831b7`. Verified archive integrity and byte-for-byte equality with the signed APK.
- **Boundary:** one primary lane plus two API-managed lanes for distinct projects. No native Account concurrency was added. No live provider traffic, phone UI/lifecycle, install-over, or physical Android concurrent execution was verified. No remote publication.

## 1.2.17 — follow-up microphone and centered model picker
- **Automated:** Gradle :app:testOnlineReleaseUnitTest and :app:assembleOnlineRelease completed. 1483 tests passed, zero failures, errors or skips. Regression checks cover ordinary final recognition on follow-ups, foreground-only bounded recovery and category/search filtering.
- **APK verified:** com.orqen.harness 1.2.17 (2119), ARM64, 16 KiB ZIP alignment, original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 594f341b5ccc9faf1821aa6d207ce3e844625d12e089a313f99224fbf0bf6c48.
- **APK ZIP:** 45,843,744 bytes, SHA-256 9fb2a0124295d5009b19b04c5584e3d75a94fece91f3616709b07b0c0726beb5; extracted contents match the signed APK.
- **Base:** exact 1.2.16 Source ZIP SHA-256 2d2351d169933ce0545e84a1cf6f0688052ba71f923256190f2ef978a831ed4d.
- **Not verified:** Physical Android microphone, actual pause/reacquisition and Thai TTS, visual/IME behavior on handset, install-over and live provider/model discovery. No remote publication.

## 1.2.16 — shared chat/call project-work routing
- **Automated:** Gradle :app:testOnlineReleaseUnitTest and :app:assembleOnlineRelease completed. 1480 tests passed, zero failures, errors or skips. Regressions cover spoken work eligibility across permission modes, explicit browser intent, published attachments, and exact unfinished-work continuation. Existing scope, permission, and transcript regressions also ran.
- **APK verified:** com.orqen.harness 1.2.16 (2118), ARM64, 16 KiB ZIP alignment, original signer SHA-256 f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f. APK SHA-256 0b9be4d762cb4ec9c101540824b595689d6b9ecce6de82270e801760f9c4bf76.
- **APK ZIP:** 45,837,077 bytes, SHA-256 158034bf36aaaded04181c255e47587cfa265a70a66dce39e4bfce1378bf317f; extracted contents match the signed APK.
- **Base:** exact 1.2.15 Source ZIP SHA-256 388b9778364102584d687dedf7db49dca637df0480fee91252af1ce4d6d43b83.
- **Not verified:** Physical Android install-over, layout and screen interaction, microphone or TTS, live account/provider execution, and changes to any actual user website. No remote publication.

## 1.2.15 — assistant presentation and same-chat follow-through
- **Automated tests and build:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1477 passed, 0 failed, 0 errors, 0 skipped. Five new tests cover malformed markup, observed-receipt-only fallback, spoken code/IDs exclusion, colloquial Thai continuation, and eligibility of matching closed work. Built revision `545c564e58ce60d297087708d49b8c326bde6ee6` from exact 1.2.14 Source ZIP SHA-256 `d8f83908058679913b7894f6dadd80d4f37b778701be0ac8daa98f20d24d1c5d`.
- **APK verified:** `com.orqen.harness` 1.2.15 (2117), ARM64, original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`, 16 KiB zip alignment. APK SHA-256 `d97bd2550a9a75861ae2c9b73fa79e30218326794113cca9a462d0c9317d4a31`.
- **APK ZIP:** 45,831,758 bytes; SHA-256 `1d7c6b53f54f7061d4203c481ca3c685bf8a24535de8a8cd6384d15d7610df42`; extracted bytes match the signed APK.
- **Not Verified:** Physical Android calls and TTS, install-over, live OpenCode Go output, or the actual saved state and website changes in the reported user workspace. No remote publication.

## 1.2.14 — call continuity and extended wake
- **Automated tests and build:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1472 passed, 0 failed, 0 errors, 0 skipped. Five tests cover permission/foreground gates, complete wake-word matching, recognition error fallback, history redaction and limits, and persisted opt-in/recipient/chat/deletion isolation. Built revision `e359e3b5512e914c83e17a6cf8daa6035f85bc5e` from exact 1.2.13 Source ZIP SHA-256 `895847b4fee2e27da4d9cd30670a57e5019e3c349a3b106f6aaf7e81924e5a0d`.
- **APK verified:** `com.orqen.harness` 1.2.14 (2116), ARM64, original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`, 16 KiB zip alignment. APK SHA-256 `3d9624be74c290add12d56a9911b9ac71dc0833a368ab9ddf6aa774b7e349924`.
- **APK ZIP:** 45,834,425 bytes; SHA-256 `12163dda2e463c30f4a4895bdea77ca06028aca9e06cb43114dea94cafd0a097`; extracted bytes match the signed APK.
- **Not Verified:** Physical Android microphone input, extended wake after 90 seconds, OEM speech cues and energy, Bluetooth, install-over, and live provider replies. No remote publication.

## 1.2.13 — bound diagnostic and continuation verification
- **Automated tests and build:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1467 passed, 0 failed, 0 errors, 0 skipped. Five added tests cover diagnostic consent, untrusted write review, explicit Thai/English continuation, exclusion of non-work/cross-chat requests, and checkpoint binding. Built revision `ef961c83ba23faaf492d15cbbeb7cb181778b1ae` from exact 1.2.12 Source ZIP SHA-256 `1a0fb9c45884fba04a37a6f05327e3c92fdd68e6d9faafc7a02728de179887ac`.
- **APK verified:** `com.orqen.harness` 1.2.13 (2115), ARM64, original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`, 16 KiB zip alignment. APK SHA-256 `00694f61d8332f323cd89150c3ee755effe87e4f7abc9e189c61ea4a8c156a6c`.
- **APK ZIP:** 45,822,115 bytes; SHA-256 `02559673e9cb66381f645f836ab2ac7e08a4a7a67a0814791bdfdf483a48de8a`; extracted bytes match the signed APK.
- **Not Verified:** Physical Android call, in-app approval display on device, install-over, and actual OpenCode Go inference or website build. No remote publication.

## 1.2.12 — project call permissions and spoken work
- **Automated tests and build:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1462 passed, 0 failed, 0 errors, 0 skipped. Five new tests cover exact-history scope and access, cross-chat rejection, retained reviews, direct utterance routing, and private speech exclusion. Built revision `02cad44f6a727d2911df984c8c7ee8fcfd12552b` from exact 1.2.11 Source ZIP SHA-256 `014a67eda40f3c34c16f747e65b664ff225d5c71a2559153696ea6c06144b874`.
- **APK verified:** `com.orqen.harness` 1.2.12 (2114), ARM64, original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`, 16 KiB zip alignment. APK SHA-256 `85c8a66a36294635d675df29d0df0767aa12ba829513ffac38b3b4f98c9f4285`.
- **APK ZIP:** 45,824,015 bytes; SHA-256 `ae810c10bae49d5bad84ca4653ba62f4973b7cc4b2bc2e29a120f6079928e6b7`; extracted bytes match the signed APK.
- **Not Verified:** Physical Android call UI, speech recognition, install-over, live OpenCode Go or other provider work; no remote publication.

## 1.2.11 — minimized standby recovery
- **Automated tests and build:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1457 passed, 0 failed, 0 errors, 0 skipped. Four new tests exercise Android error classification, bounded recovery, and retention of the original window with stale callback invalidation. Built revision `0c60141d5bae45dc9fb101f7ba5a8e6912fd44ab` from the exact 1.2.10 Source ZIP SHA-256 `746db0ccbcc63d513bfd1e005f0bffe093421bea83516691468a95e8a1984cf8`.
- **APK verified:** `com.orqen.harness` 1.2.11 (2113), ARM64, original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`, 16 KiB zip alignment. APK SHA-256 `dd534a090dfa64b981d2e141a3a053a242fca8818b41bd370836efc26f499ee2`.
- **APK ZIP:** 45,819,370 bytes; SHA-256 `09cb4a1d12717290fe8a3ee8d3d2e9af979681b526e0a15a2876d80968a7f5ae`; extracted bytes match the verified APK.
- **Not Verified:** actual Thai speech, handset symptom and exact device error code, panel/minimized behavior on physical Android, install-over on a phone, live Antigravity and other providers. Account execution was not expanded. No remote publication.

## 1.2.10 — AI call wake phrases and barge-in
- **Automated tests and build:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1453 passed, 0 failed, errored or skipped. Six added tests plus updated voice tests cover default/custom phrases, storage and duplicate checks, scope of wake-only words, moderate speech windows, echo discrimination, final-result-only handoff and bounded rearming. Built commit `9efb7e646271e140c2478c11d5358e853ffe7be6`, exact 1.2.9 Source ZIP SHA-256 `061de0ce72c1a09ac5bdac6a440e2856cd65beda3f0fceebbe5b709bcac1599c`.
- **APK verified:** `com.orqen.harness` 1.2.10 (2112), ARM64, checked 16 KiB alignment and original signing certificate SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`. APK SHA-256 `2478400199ca95635c757e7b3ee2b135ec42c0667ccc756a1ffc9d14c2910e25`.
- **APK ZIP:** 45,816,411 bytes; SHA-256 `4bbc9863385ac565faa90c85226c95818707650a7500b7cca0756a23a0e38a96`. Unpacked bytes match the signed APK.
- **Not verified:** physical Android microphones, actual acoustic interruption latency, echo cancellation, Thai speech recognition across devices, Bluetooth, installation over the older app on a handset, or live provider calls. Synthetic PCM levels are not measurements from a handset. No remote publication.

## 1.2.9 — Antigravity sign-in status
- **Automated tests and build:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1447 passed, 0 failed, errored or skipped. Six new tests cover help capabilities, official status independent of catalog, signed-out versus network, unknown status without misusing the legacy fallback, legacy model output, and safe exchange categories. Built commit `5cfd4612a48bd8a83e6e84d1d771566a21094d7b`, exact 1.2.8 Source ZIP SHA-256 `0d22dc518ae3dcd066a8fa993e441eddd7e460a05cc3e7a83da43a36d6cf8404`.
- **Official CLI signed-out check on Linux:** Google Antigravity CLI x86-64 1.5.31 advertised `--no-browser` and `--status`. On a disposable home, `login --status` returned the expected signed-out result with exit 1; `models` separately returned a sign-in requirement. No account, token or authorization code supplied; connected state was exercised with synthetic probe fixtures only.
- **APK verified:** `com.orqen.harness` 1.2.9 (2111), ARM64, checked 16 KiB alignment and original signing certificate SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`. APK SHA-256 `b351a2fd4998e8e425701c4d3d8c45322db2ab20f70a332129ca5f4732dd9fb8`.
- **APK ZIP:** 45,806,830 bytes; SHA-256 `1b44c512273c1dfe074cc022a6cd416e25657d28280bc187efb04021a76e212f`. Unpacked bytes match the signed APK.
- **Not verified:** Google code exchange with a live account, account/model entitlement, Android/PRoot behavior on a physical handset, and install-over on a phone. No remote publication.

## 1.2.8 — Project names and directory search
- **Automated tests and build:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1441 passed, 0 failed, errored or skipped. Seven new tests cover GitHub picker and HTTPS title derivation, duplicate title/UUID/workspace separation, aliases, exact/partial local lookup, safe ambiguity, and separation from compound work. Built commit `fa3accbb8845d62d4aac3239cd514309d9ea59bc`, exact 1.2.7 Source ZIP SHA-256 `415d18870d3fcf11d4df979a41bbe65bdc76d816943eeb1eb8baad1490a03a43`.
- **APK verified:** `com.orqen.harness` 1.2.8 (2110), ARM64, checked 16 KiB alignment and original signing certificate SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`. APK SHA-256 `80545993e5ec8aaf5f1ee300e9588463953df32baef70eb905eaa5a33375635a`.
- **APK ZIP:** 45,802,128 bytes; SHA-256 `97deed2d221c12871f4ce338e39f36c27400edf5bb613071e25b84ad5176e3b4`. Unpacked bytes match the signed APK.
- **Not verified:** physical Android, actual login/clone with a live GitHub account, model decisions on a live API, microphone/voice and visual acceptance on a handset. No remote publication.

## 1.2.7 — Global providers and models
- **Automated tests and build:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1434 passed, 0 failed, errored or skipped. Five new tests cover shared scope, exact account/model identity, no account access to the Managed tool route, native CLI command/config restrictions, and terminal response validation. Built commit `6bffbe05a173a35170857077fca24d51e7d3edb9`, exact 1.2.6 Source ZIP SHA-256 `cc0087241b1dd54ab05b09eb20453d0b4f3ea08f737757b6db8e9e17f04643d5`.
- **CLI smoke on Linux, unauthenticated:** official Antigravity x86-64 1.5.31 printed the temporary custom agent name and accepted the command shape up to its expected authentication error. This does not prove tools were disabled in an authenticated session or that responses, entitlement, login, and calls work on a phone.
- **APK verified:** `com.orqen.harness` 1.2.7 (2109), ARM64, checked 16 KiB alignment and original signing certificate SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`. APK SHA-256 `1d257de32089d6a8f59e964cb23ac24a2cb5b05c35485c8dbbdba93e6a8815f6`.
- **APK ZIP:** 45,797,871 bytes; SHA-256 `81d468255b4d3faef2887b05cd9c4795fb8be82766e3d8b3e5856e921fec8d6e`. Unpacked bytes match the signed APK.
- **Not verified:** physical Android, install-over on a handset, microphone/audio, live Antigravity and Claude accounts and live API inference. No remote publication.

## 1.2.6 — Voice work in project chat

- **Build and automated tests:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`: 1429 passed; zero failed, errored or skipped. New regression tests check selected work-mode mapping, exact project/chat live UI projection, duplicate-free merge, and queued versus terminal states. Final build commit `7a806406db3ab47d5c180a8fa510d64efd499e49`; exact 1.2.5 Source ZIP SHA-256 `37a953dc866c099b2c97d56e6fde222035ee214d51ee9a56d6bf76667945475d`.
- **APK:** `com.orqen.harness` 1.2.6 (2108), ARM64. Verified original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f` and 16 KiB zip alignment. APK SHA-256 `045aa9b79e267c1a3402bfa61aba6ce8bbaa1d53c6d12730dfecd78fc2311ee0`.
- **APK ZIP:** 45,789,849 bytes; SHA-256 `843bcf4a238e42eef0155fcfbe068c36e48123e83ccbca09b7c2d2f7a0c43cbb`; unpacked APK matches signed bytes.
- **Not verified on physical Android or a live provider:** No microphone, real account inference, on-device approvals, running-call or end-to-end UI test. No remote publication.

## 1.2.5 — Workspace tools

- **Build and automated tests:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`: 1425 passed; zero failed, errored or skipped. New tests check separate assistant chat/call routing and browser/terminal routes. Build commit `ae3670e91d0513beab62bfdab0bd38a73dc26484` from the exact 1.2.4 Source ZIP SHA-256 `e1359214060d550b8023b20a4aaa1e5af92c6f1ec3bce1a1d9c149811fadb8c4`.
- **APK:** `com.orqen.harness` 1.2.5 (2107), ARM64. Verified original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f` and 16 KiB zip alignment. APK SHA-256 `79d5cd6a7a250a174cb6036f1558b5afbe5237476d3d593c89a424ac31565d12`.
- **APK ZIP:** 45,785,248 bytes; SHA-256 `df3e70411ab1b111517a6b49137253a5e72aa4d3e33a7b42530997ad03611178`; unpacked APK matches signed bytes.
- **Physical Android not verified:** Dropdown placement, accessibility navigation, audio/call continuity and tap interactions have not been tested on a handset. No remote publication.

## 1.2.4 — Workspace status

- **Build and automated tests:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`: 1423 passed; zero failed, errored or skipped. Three added tests cover neutral failure cards, live-work tint, and label contrast in default light/dark Material color schemes. Build commit `a3994ba087c160ac7d0f1e0e8eee7a4a1bf671dd` from the exact 1.2.3 Source ZIP SHA-256 `e39ef79ba2fde1557b574e4c12edc6e9ee3fdb3879c36eaa7b1448033fee2bf8`.
- **APK:** `com.orqen.harness` 1.2.4 (2106), ARM64. Verified original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f` and 16 KiB zip alignment. APK SHA-256 `96bd3c4769132af2834133ffd5a1affb648dabb83071fb0c5f43568439c516ba`.
- **APK ZIP:** 45,780,145 bytes; SHA-256 `2c34d410033e20be1c7a1e7774b819a5c24c2236491368b72192bde4829714ee`; unpacked APK matches signed bytes.
- **Physical Android not verified:** Visual appearance, interaction and install-over have not been tested on a handset. No remote publication.

## 1.2.3 — Project toolbar

- **Build and automated tests:** Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`. 1420 passed, 0 failed/errors/skipped, including four project toolbar regression tests (Robolectric). Exact 1.2.2 source base SHA-256 `ebc3a97ab8c0935af3bd8cc95c1f36ba2d015d1c89122519f5c5989d59bbc5b7`. Built code revision: `4ddc41c619ead635ef8840014eb4fcfcf9f2c789`; only handoff docs were updated after the build.
- **APK:** `com.orqen.harness`, 1.2.3 (2105), ARM64, verified with the original signing certificate SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`; 16 KiB alignment verified. APK SHA-256 `27fcf46ff0c42883413876650904528001d5d89a6578cdbfff74a0509c8dc1d5`.
- **Compressed APK ZIP:** 45,782,181 bytes, SHA-256 `3cae40d7193d5f949c01e4fff6de1663b4dd3960119aa6fe99a3bf9e712003ab`; unpacked bytes match the signed APK.
- **Not verified on a physical device:** Android rendering and tapping of the toolbar, installation over an existing build on a handset, and platform/provider behavior. No handset connected to ADB. No remote publication.
## 1.2.2 — ZIP type and link existing GitHub verification

- Base: Orqen 1.2.1 Source ZIP SHA-256 `882871f246fb9856f2d67e6eef6c46a83694799b15a0e606c5666b304e70a6ea`. Compiled commit `96fee88698285ea922d09ae77c524ced075bc38e`.
- **Automated Tests Passed:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1,416 tests, 0 failed/errors/skipped. ZIP detection fixtures cover wrapped roots, plain Java/Node evidence and mixed types. Real local Git fixtures verify no source change, no commits or network writes on link, and rejection of conflicting remotes. The existing Git push script's local bare-remote fixture verifies original import ZIP exclusion.
- **APK Build Passed:** `com.orqen.harness`, 1.2.2 (2104), ARM64, 16 KiB zipalign. Original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`. APK SHA-256 `18eb200ea5ddca80cb5676ad9925f80383c80014b058e9dac8d45547684164a4`.
- APK ZIP: 45,781,381 bytes, SHA-256 `44e75b8a02452183d5d94f7227e2c5c6c8112d8829cc64eebbc135c8205988d5`. Extracted APK matches.
- **Physical Android / live GitHub account: Not Verified.** The automated run did not connect a GitHub account or publish source. See [handset acceptance](ZIP_GITHUB_1_2_2.md).

## 1.2.1 — Project provider chooser verification

- Base: Orqen 1.2.0 Source ZIP, SHA-256 `d16309a03e13a4be87cb25e302b97131b4452061867648d9bb86e26ccc509169`. Compiled commit `d845225a931abd7c6d85e4ac6d614695fa3be8fb`.
- **Automated Tests Passed:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1,410 passed, 0 failures/errors/skipped. Covers all supported choices, runtime and account separation, saved cross-engine profiles, provider persistence, native-versus-API separation, and existing Global/Project model regressions.
- **APK Build Passed:** `com.orqen.harness`, 1.2.1 (2103), ARM64, 16 KiB zipalign, original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`. APK SHA-256 `b4d486c4f679be01e9e14aac6f58992065fff2000882b3b5422cac62e43d3a05`.
- APK ZIP: 45,754,385 bytes, SHA-256 `3d4937b12e2387f517a95ab0225da6d79d8dbbfe3b42aeb050b9c98c207ccf19`. ZIP extraction matches the signed APK.
- **Not verified on a physical Android phone or with a live vendor account.** See [scope and handset acceptance](PROJECT_PROVIDER_CHOOSER_1_2_1.md).

## 1.2.0 — Workspace release verification

- Exact base: Orqen 1.1.100 Source ZIP, SHA-256 `5e2af30aa0aebd2394f0d350416e4213e7c121c51997e668344e30e7560f0c36`. Compiled source commit `b60ef8a2413c40110725d315a51e516d4b158258`. Preserves the Antigravity direct sign-in patch.
- **Automated Tests Passed:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1,406 tests passed, 0 failures, 0 errors, 0 skipped. Added six checks for speaker-text echo, fuzzy echo, Thai partials and interruption commands, silence/noise, and sustained input. These are not tests of Android's live microphones or recognition engine.
- **APK Build Passed:** `com.orqen.harness` 1.2.0 (2102), ARM64, 16 KiB zip alignment; original certificate SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`. APK SHA-256 `65bcd675b7eff6140c122e605dad51513df29ef786ca09ad228d94875aa0decf`.
- APK ZIP: 45,742,411 bytes, SHA-256 `9a95b234c1f53508fed0790ed300e056b736345b9ecb133373bd7d48af30f86f`. ZIP passed validation and the extracted APK matches.
- **Physical Android, speaker AEC and live Google account: Not Verified.** No physical handset attached; microphone/recognizer arbitration, actual interruption/latency and OAuth completion remain handset checks. See the [acceptance checklist](VOICE_BARGE_1_2_0.md).

## 1.1.100 — Antigravity login hotfix verification

- Exact baseline: Orqen 1.1.99 source, SHA-256 `2a8756fe356bdc2203d6f5bd89039ae335b77f2c4ad962dd083f522fd99cfe57`. Compiled source commit `eae578b2b8afb5f1a85b78bbeb0ca4bd3da403fc`.
- **Real CLI, Linux/QEMU ARM64 with glibc 2.31:** verified Google's pinned 1.5.31 archive digest; `login --help` advertises the direct command, and `login --no-browser` on piped stdin produced the official Google OAuth URL and waited for code. 1.5.20 did not expose the command in its help. No account or code used.
- **Automated Tests Passed:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`; 1,400 tests, 0 failed, 0 errors, 0 skipped. Includes direct-command selection on real help format, line framing, URL parser, old CLI and Android browser intent regressions.
- **APK Build Passed:** `com.orqen.harness`, 1.1.100 (2101), ARM64, 16 KiB zip alignment, same certificate as 1.1.99 (SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`). APK SHA-256 `c2082d68d6af1447023e5cb5a49e934e81434f58851d1365cf7e5be11fe63b84`.
- APK ZIP: 45,732,914 bytes, SHA-256 `1b5fdf420e5939314ae220285d92bc5c129af06083a8562b2a484eb72436675e`. ZIP validated; extracted APK hash matches.
- **Physical Device / Live Google Account: Not Verified.** No Android device/account used. Still requires a handset check of upgrade, browser launch, code exchange, persistence, and actual model list access. No publication.
- See [login scope and acceptance](ANTIGRAVITY_LOGIN_1_1_100.md).

## 1.1.99 — Android Workspace verification

- Exact base was delivered 1.1.98 source, SHA-256 `afe61737510a18994d1faa9e74164d5e83bce6073fc0de265c3da40fd71516da`.
- **Automated Tests Passed:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`. 1396 tests, 0 failures, 0 errors, 0 skipped. Coverage includes bounded nickname wake/ambient rejection, playback tail and watchdog, speaker/earpiece interruption policy, Full Access two-color persistence and mixed batch review, capsule clamping and existing Global provider/settings regressions.
- **APK Build Passed:** `com.orqen.harness` 1.1.99 (2100), ARM64; original signing certificate SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`; zipalign 16 KiB; no `SYSTEM_ALERT_WINDOW` in built APK. APK SHA-256 `5b01413fb14c4c577bc5947c17868c6ce4fd5b0e9097140e6f5edfe2932c3155`.
- APK ZIP 45799588 bytes, SHA-256 `8459b771691b36ed0b7eeddc6f2da40477c2a64c70d0f999196582d9915d4124`; extracted APK hash matches signed APK.
- **Physical Device / Live Provider: Not Verified.** No physical Android attached; no actual wake recognition, TTS continuity, focus events, or visual/touch routing claimed. No provider account was used. See [handset checklist](GLOBAL_CALL_1_1_99.md).

## 1.1.98 — Android Workspace verification

- Exact base was the delivered 1.1.97 source (SHA-256 `2b6df757c6060433008972e765abe1b12f489d7e76187c920b59fbf1c77057ce`).
- **Automated Tests Passed:** `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` (2099 / 1.1.98); 1390 tests, 0 failures, 0 errors, 0 skipped.
- New coverage: synthetic agy terminal/URL/verification evidence, Android external browser Intent in Robolectric, Global/Project schema and dispatch scope, durable palette and speech-rate repository, Global Call tool dispatch into real ViewModel, revision-conflict undo, partial batch failure, existing independent provider regression. No live Google identity or physical audio/UI is implied.
- **APK Build Passed:** `com.orqen.harness`, ARM64, APK verified with original signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`, 16 KiB zipalign. APK SHA-256 `4941258048eefe8b7579f26cc8a47f8c1ed08d6cd54de963eb5264a9e662d635`.
- APK ZIP 45793435 bytes, SHA-256 `536382bd10677dfbdc911ffaf47170e324df2470d8e10cb57d3bcd5348620c84`; decompressed APK hash matches the signed APK exactly.
- **Physical Device / Live Provider / Google OAuth: Not Verified.** No physical Android attached. Did not use a Google or Apexie account. External-browser round-trip, installed agy version/entitlements/restart, live speech and theming, physical call survival and token/cost impact remain unverified. No push/publication.
- See [OAuth scope](ANTIGRAVITY_OAUTH_1_1_98.md) and [Settings scope](SETTINGS_CONTROL_1_1_98.md).

## 1.1.97 — Android Workspace release verification

- **Automated Tests Passed:** Gradle :app:testOnlineReleaseUnitTest :app:assembleOnlineRelease; 1379 tests; failures 0, errors 0, skipped 0. Provider binding, permission scope, call/queue/card policy and exact request attribution exercised.
- **Local transport integration:** Two actual concurrent HTTP requests against distinct localhost fixtures; checked independent endpoint, synthetic authorization, model and project prompt. No real vendor or Android agent workers were used by this test.
- **APK Build Passed:** com.orqen.harness 1.1.97 (versionCode 2098), ARM64, same signing certificate as 1.1.96, zipalign 16 KiB. No SYSTEM_ALERT_WINDOW permission requested. APK SHA-256 2ea121a177d418878d49abd57b838df993a977ad3cb870ba1e0ae8b9d74bfa18.
- APK ZIP: 45762223 bytes; SHA-256 5a12d534dc54d70bef5d672c6469d1ac318911d7017350bbfafb0b35282a15ee; extracted APK verified against signed bytes.
- **Physical Device / visual automation: Not Verified.** No physical Android attached; no claim of live call, microphone, notification, composition/layout or simultaneous Android agent runtime verification.
- **Live Provider Verified: Not Verified.** No live Apexie/DeepSeek credentials used and no cost claims.
- [Implemented and remaining acceptance](PROJECT_PROVIDERS_1_1_97.md). No remote push or publication.


## 1.1.96 — Android Workspace release verification

- **Automated Tests Passed:** Gradle :app:testOnlineReleaseUnitTest :app:assembleOnlineRelease; 1366 tests; failures 0, errors 0, skipped 0. Includes constrained JSON, bounded packed Git/index, queue recovery, device review and argument validation, Browser binding, MCP configuration binding and resume receipt regressions.
- **APK Build Passed:** com.orqen.harness 1.1.96 (versionCode 2097), ARM64, APK signature matches prior releases, zipalign 16 KiB. APK SHA-256 9f5d94f7cde536108d4138226658a7ec0c8d0b70ccd6494dbc18e3c8eb2aa79f.
- Real Git integration fixture: produced a local delta with git gc, decoded it with the compiled app reader, and compared byte-for-byte with git cat-file.
- APK ZIP: 45729005 bytes; SHA-256 ef50acbbf6099be79f768d0044dfaadb31d5f7ca8cc2db93812a5e4156228661; extracted APK verified against signed bytes. READ_CALENDAR and SET_ALARM present; WRITE_CALENDAR absent.
- **Physical Device Verified: Not Verified.** No physical Android attached: UI/audio, Calendar/Clock, WebView, scheduling with handset lifecycle, and handset filesystem behavior not exercised.
- **Live Provider Verified: Not Verified.** No authorized live Apexie test/billing profile used; no savings claim.
- **Implemented / Partial / Not Implemented:** see [six-area scope and acceptance](SCOPED_EXECUTION_1_1_96.md). Isolated execution unavailable for arbitrary project code; no Git push or release publishing.


## 1.1.95 — Android Workspace build
- Gradle :app:testOnlineReleaseUnitTest :app:assembleOnlineRelease ผ่าน: **1355 tests; failures 0, errors 0, skipped 0** (version arguments -PappVersionCode=2096 -PappVersionName=1.1.95).
- APK com.orqen.harness, 2096, ARM64, ตรวจลายเซ็นเดิมและ zipalign 16 KiB ผ่าน; APK SHA-256 6cb155d78ecaf5832f538993e67f860c42e534f3975047d5935ea68516fd65de.
- ZIP APK 45708712 bytes; SHA-256 edf53fe90b153baccb1a3bd18ae41eb502bf10f2579daecc5a2d430e648f8125; แตกกลับและตรวจ hash ตรง.
- Automated coverage includes Global/Project tool denial, Git evidence, queue resume journals, calendar time windows, MCP evidence privacy, Skill revision safeguards, browser counters and bounded conversation memory.
- **Not Verified:** Android จริง (task resume after backgrounding, Calendar permission/provider, Clock, audio/call routing, signed-in Browser, UI and Android secure directory support), Apexie/GPT-6.2-Astra จริงและค่าใช้จ่าย. ไม่ push/publish.


## 1.1.94 — Android Workspace build
- Gradle :app:testOnlineReleaseUnitTest :app:assembleOnlineRelease ผ่าน: **1334 tests; failures 0, errors 0, skipped 0** (version arguments -PappVersionCode=2095 -PappVersionName=1.1.94).
- APK com.orqen.harness, 2095, ARM64, ตรวจลายเซ็นเดิมและ zipalign 16 KiB ผ่าน; APK SHA-256 20185187077ff265fcfbd84e0b7be94d708cfb1be5caadd825cb52b8d975e95f.
- ZIP APK 45666625 bytes; SHA-256 fe6f846ae3049ee00d3ad9341152f1cd1399ad10f5067279fc2c9560d9e656ff; แตกกลับและตรวจ hash ตรง.
- automated coverage includes scope denial, allowed file-tool catalog, queue recovery, anchored source/version checks, receipt filtering, calendar draft parsing and budget bounds.
- **Not Verified:** Android จริง (foreground job delivery, calendar editor, audio/call routing, microphone, UI, Android secure directory support), Apexie/GPT-6.2-Astra จริงและค่าใช้จ่าย. ไม่ push/publish.


## 1.1.93 — Android Workspace build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน: **1323 tests; failures 0, errors 0, skipped 0** (version arguments `-PappVersionCode=2094 -PappVersionName=1.1.93`).
- APK `com.orqen.harness`, 2094, ARM64, ตรวจลายเซ็นเดิมและ zipalign 16 KiB ผ่าน; APK SHA-256 `6bdd0d2cbf75fc842c400a6a593e098c9a0fd118aef29fe0fc6ab9863557ebda`.
- ZIP APK 45617996 bytes; SHA-256 `3a59c42a5c32c03cfa701ea88cce9b3a92ce8f560fa5b175a4565d62fc858dea`; แตกไฟล์กลับและตรวจ hash ตรงกับ APK ที่เซ็น.
- รัน fixture สังเคราะห์ทดสอบการอ่านข้อมูล benchmark สามเวอร์ชัน: เมื่อไม่มียอดเรียกเก็บจะไม่สร้างเปอร์เซ็นต์การประหยัด.
- **Not Verified:** Android จริง (การแสดงผล, เสียงแจ้งเตือนจากเครื่อง, พูดแทรก, ระหว่างโทรศัพท์จริง, Bluetooth, routing) และการเปรียบเทียบค่าใช้จ่าย GPT-6.2-Astra ผ่านบัญชี Apexie จริง. ไม่ push/publish.


## 1.1.92 — integrated Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน: **1303 tests; failures 0, errors 0, skipped 0**.
- APK `com.orqen.harness`, 2093, ARM64, ตรวจลายเซ็นเดิมและ zipalign 16 KiB ผ่าน; APK SHA-256 `b10c029595b4c599ec32ea4721e64eb8403f8c909f961b6bc2167acfeaad620a`.
- ZIP APK 45576121 bytes; SHA-256 `eb123c3f0ac043c090a3d1cfa807f33f1d52f1a9f495313fc8fcfae2af4ac2ad`; แตกไฟล์กลับและตรวจ hash ตรงกับ APK ที่เซ็น.
- ทดสอบการคง prefix/อ้างอิงผลอ่านแบบไม่ใช้ API, scoped pricing, กติกาผู้ช่วยและกิจกรรม/ระดับไมค์ด้วยเทสต์ JVM; ไม่มี Android จริงและไม่มีผล GPT-6.2-Astra/Apexie แบบเรียกเก็บเงิน. ไม่ push/publish.


## 1.1.91 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1284 tests**, fail 0, error 0, skip 0.
- เพิ่ม 10 เทสต์: Base URL/โปรโตคอล Apexie และ endpoint จากผู้ให้บริการอื่น, เกณฑ์ดึงโมเดล/เลือกเมื่อมีตัวเดียว, ข้อผิดพลาดแบบไม่เปิดเผยข้อความเซิร์ฟเวอร์, ไม่ยอมรับ HTML เป็นคำตอบโมเดล, ทดสอบ GET และ POST กับ API จำลองในเครื่อง, โหมดลำโพงไม่เข้า communication route และการลบเฉพาะสายที่เลือกไม่แตะแชท และการส่งงานไปโปรเจกต์เป้าหมายกับการจำแนกคำสั่งจัดการแอป.
- ตรวจ APK ARM64, package com.orqen.harness, 2092, ลายเซ็นเดิม, zipalign 16 KiB, manifest microphone service และ ZIP Deflate.
- ยังไม่ทดสอบบนมือถือจริง: เสียงลำโพงเทียบ 1.1.85, แผงค้นหา, การลบสายจาก UI. ไม่ได้เชื่อมบัญชี Apexie จริง ไม่ push/publish.
- APK SHA-256 `d721745cd16ed0c30d8713d5dc3f8c047b159117a9595d4b9997e5ad6014a808`; APK ZIP 45,372,779 bytes SHA-256 `99b240a28da3546436993e7dea2411609d0d12e36b40c8f75011414f8f574860`. Commit โค้ด `d5340608775872dfdad347e404ca14df5aded277`, tree `e97fd3fd81820ae936bc2511dc079c89655c62c2`.

## 1.1.90 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1274 tests**, fail 0, error 0, skip 0.
- เพิ่ม 7 เทสต์: ใช้เวลาจากเครื่อง, การรอให้ช่องเสียงนิ่ง, การตอบชื่อโปรเจกต์และรับก่อนตรวจ; และใช้คีย์จำลองตรวจว่า โปรไฟล์สองรายแม้ใช้ URL เดียวกันไม่แชร์คีย์/คีย์สำรอง; เปลี่ยน URL ไม่ใช้คีย์และเฮดเดอร์เดิม; ไม่ผูกคีย์รวมเก่าอัตโนมัติ; ลบเฉพาะโปรไฟล์เดิมและไม่เลือกผู้ให้บริการ Custom อื่นแทน.
- ตรวจ APK ARM64, package com.orqen.harness, 2091, ลายเซ็นเดิม, zipalign 16 KiB, manifest permission ของช่องเสียงกับ microphone service ไม่ export และ ZIP Deflate.
- ไม่ได้ทดสอบบนมือถือจริง: การเพิ่ม สลับ หรือลบโปรไฟล์, ตำแหน่งเสียงคำแรก และเสียงตอบก่อนตรวจ. ไม่ได้เชื่อมผู้ให้บริการจริง ไม่ push/publish.
- APK SHA-256 `ebe7cd08afaf46fb5a439a330ad707ab451cffc236245294ce6c8b6eafa297a9`; APK ZIP 45,328,263 bytes SHA-256 `8ad9a797cd87a45fbb43854cfeaf7898a177095756e6bbb7b1d60ff336e19f83`. Commit โค้ด `43ff915b99d9768e24a21cc7da75a19d851ab899`, tree `5d172123a8ebf599f4a1950bfbe497b79b3c67b6`.

## 1.1.89 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1267 tests**, fail 0, error 0, skip 0.
- เทสต์ใหม่ตรวจคำถามนับจากระบบจริงและคำชี้แจงภาษาไทย, รายการหลายหน้าไม่สลับเลข, รายการว่าง, การขอแอปติดตั้ง/จัดการโดยคำสั่งจากผู้ใช้, คำแนะนำหรือคำปฏิเสธไม่เปลี่ยนแอป, ช่องเสียงสองแบบ และคำเรียกออแคน.
- ตรวจ APK ARM64, package com.orqen.harness, 2090, ลายเซ็นเดิม, zipalign 16 KiB, manifest permission ของช่องเสียงกับ microphone service ไม่ export และ ZIP Deflate.
- ยังไม่ทดสอบบนมือถือจริง: เสียงออกช่องไหนจริง การตัดเสียงสะท้อน ตอนเริ่ม/วางสาย การนำทางหน้าแชทใหม่ สกิลติดตั้งจริง หรือการเชื่อม GitHub MCP. เทสต์ route ของคำสั่งไม่ได้เรียกเครือข่ายหรือดาวน์โหลดสกิล. ไม่ push/publish.
- APK SHA-256 `fdb2d8ddc677879415215f9a8581b0c180b440a826195a37995c75b789515854`; APK ZIP 45,296,012 bytes SHA-256 `440c325b52e50a2695d604bc40baab7f9aad068e90f6111ac8da4e62bbc3c0c1`. Commit โค้ด `4118b3116c911140e7a113a10352620e90852402`, tree `a0f8b4d1a9bafa1c60e4ae78b12b1182340a5dcc`.

## 1.1.88 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1263 tests**, fail 0, error 0, skip 0.
- เทสต์ใหม่ตรวจการเรียกชื่อ/วางสายแบบตรงคำ, การสะสมผลช่วงเสียงโดยไม่ซ้ำ, การตัดสินสัญญาณต่อเนื่องแทนเสียงกระแทก, เลขอิงรายชื่อเดิมแม้ลำดับโปรเจกต์เปลี่ยน, และปฏิเสธงานที่ไม่ตรงชื่อ/เลขหรือโปรเจกต์ถูกลบ.
- ตรวจ APK ARM64, package com.orqen.harness, 2089, ลายเซ็นรุ่นแชทเดิม, zipalign 16 KiB, manifest microphone service และ Live Update permission รวมถึง resource ไอคอนโทร.
- ไม่ได้ทดสอบกับเครื่องจริง: AEC ขณะเล่นเสียง, Bluetooth/ลำโพง, คุณภาพถอดเสียงยาวไทย, การพัก/ปลุกสายบนเครื่อง, การเปลี่ยนโปรเจกต์จริงจากเสียง หรือการแสดง Live Update ข้างกล้อง. ไม่ push/publish.
- APK SHA-256 `617d59149925992e19696f08e7ae605d4fc8f912856ebc3faab7ac6f34699e46`; APK ZIP 45,279,966 bytes SHA-256 `928439dd2b06eca9ae9d26fcf2214d75e773c85261ef13d371d314aec94bf96f`. Commit โค้ด `a62f0af805d74e5bdaf25f62720c2cf88c830f54`, tree `f3bae7d2d6882458951f0fb0d0fbcf1d25f73256`.

## 1.1.87 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1258 tests**, fail 0, error 0, skip 0.
- เพิ่ม 9 เทสต์: แยกสนทนากับคำสั่งงาน/โพสต์สรุป; เลือกไฟล์แนบจากข้อความผู้ใช้ที่ส่งในแชท; ไม่อ่านผลของเทิร์นอื่น; ตัดโค้ด/อีโมจิและจำกัดเสียงสรุป; ประวัติสายอยู่หลังวาง แยกตามโปรเจกต์และแชท และลบได้ตามแชทต้นทาง; ตรวจรูปแบบอินพุตรูปของ OpenAI Chat/Responses และ Anthropic.
- ตรวจ APK ARM64, package com.orqen.harness, 2088, ลายเซ็นรุ่นแชทเดิม, zipalign 16 KiB, manifest microphone service ไม่ export, ZIP Deflate และ SHA ของไฟล์ที่แตกแล้ว.
- ยังไม่ทดสอบบนโทรศัพท์จริง: ภาษาไทย ไมค์/เสียงพูด การสลับแอป หน้าจอล็อก และงานจริงผ่านโมเดล/การมองรูป. ไม่มีการ push หรือ publish.
- APK SHA-256 `296ed86f793ccc9690affd9bbe80360e810e78e9e411397a0820f875014f64ca`; APK ZIP 45,238,031 bytes, SHA-256 `d9a8c52598ad1b5aea40a60a9bd421d2d1941b8692de52820cff8739f12c3658`. Commit โค้ด `fc5d5dff44a3cf6339c30ed4d7cc9273c22a2c34`, tree `7ff8516b74a19ff42fbd40e7a7776200f9bd37f3`.

## 1.1.86 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1249 tests**, fail 0, error 0, skip 0.
- 3 เทสต์ใหม่: ยกเลิกผลเสียง/โมเดลเก่าหลังพูดแทรกหรือวางสาย; ข้ามโค้ด URL และอีโมจิ; จำกัดบริบทบทสนทนาและส่งคำสั่งล่าสุด. ตรวจ foreground microphone service และ permission ใน APK.
- ไม่ทดสอบเสียงจริง, ผลสลับแอป/แจ้งเตือนบนเครื่องจริง, หรือผู้ให้บริการจริง. ไม่ push.
- APK versionCode 2087, ARM64, `com.orqen.harness`; ตรวจ apksigner (signer รุ่นแชทเดิม), zipalign 16 KiB, aapt และ ZIP Deflate/SHA-256.
- APK SHA-256 `85c001ae29dcab2e597726866b5f30f3fd3d2b081fae6427ea2250ee614a690a`, ZIP 45,211,068 bytes. Commit โค้ด `9dbf995fca52a073380568ab13a4fe9cd3e55d7d`, tree `7e42033479f48285c4e3a841cf8e233668974735`.

## 1.1.85 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1246 tests**, fail 0, error 0, skip 0.
- เพิ่ม 6 เทสต์: ตัดผลซ้ำ/ผลหลังยกเลิก; ข้อความเป็นร่างหรือส่งโดยไม่ส่งไฟล์แนบหรือร่างเดิมโดยพลการ; ความสัมพันธ์คำสั่งพูดกับคำตอบที่เสร็จแล้ว; ข้ามโค้ดกับ URL ตอนอ่าน. ตรวจ manifest ใน APK ว่ามี permission และ service queries สำหรับไมค์/TTS.
- ไม่ทดลองใช้ไมค์ คุณภาพภาษาไทย หรือ TTS บนมือถือจริง; ไม่ได้ต่อผู้ให้บริการเสียงเสียเงิน และไม่ได้แก้เกมหรือ push.
- APK versionCode 2086, ARM64, `com.orqen.harness`; ตรวจ apksigner (signer รุ่นแชทเดิม), zipalign 16 KiB, aapt และ ZIP Deflate/SHA-256.
- APK SHA-256 `6661aa21afb093ed0e805ce2d726c0b204b847033711794279ae061e3bea7eff`, ZIP 45,184,596 bytes. Commit โค้ด `857e4c0c94a4e734a9f8ab693fae503a46ce25d9`, tree `5e3a22bb8847432b7314aa78d25cf0d8f0dcab83`.

## 1.1.84 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1240 tests**, fail 0, error 0, skip 0.
- เพิ่ม 4 เทสต์: เก็บค่าในแชทเดียวโดยไม่เปลี่ยน Context หรือค่าแชทอื่น; ย่อแล้วไม่คืนยอดโทเคน; เพิ่มเพดานแล้วทำคำขอถัดไปในเซสชันเดิม; ลดจนยอดสูงกว่าเพดานแล้วหยุดก่อนส่งเพิ่ม. ผู้ให้บริการในเทสต์เป็นตัวจำลอง.
- ไม่ทดลอง UI บนมือถือจริง ไม่ทดสอบกับผู้ให้บริการจริง ไม่แก้เกมและไม่ push.
- APK versionCode 2085, ARM64, `com.orqen.harness`; ตรวจ apksigner (signer รุ่นแชทเดิม), zipalign 16 KiB, aapt และ ZIP Deflate/SHA-256.
- APK SHA-256 `a6c563a6705b74c7bf5de62602c61325ac9f1f6b081cd972aa640c8a4b417194`, ZIP 45,161,631 bytes. Commit โค้ด `9c29463e50bb3aa32522c26d563629d0cc7b21b5`, tree `01e9ae6f2000c7b7ef6046424813f1700bddccea`.

## 1.1.83 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1236 tests**, fail 0, error 0, skip 0.
- เพิ่ม 4 เทสต์: ผู้ให้บริการจำลองทำไฟล์จริงต่อหลังรายงานว่ายังเชื่อมไม่ครบโดยไม่ต้องรับข้อความเพิ่ม; คงข้อจำกัดสิทธิ์; หยุดเมื่อไม่เกิดการแก้จริง; เปิดแผนที่บันทึกไว้และไม่ใช้ผล Headless ปิดงานฟีเจอร์แทนการแก้.
- ไม่ทดสอบบนมือถือจริงหรือผู้ให้บริการจริง ไม่แก้ไฟล์เกมและไม่ push.
- APK versionCode 2084, ARM64, `com.orqen.harness`; ตรวจ apksigner (signer รุ่นแชทเดิม), zipalign 16 KiB, aapt และ ZIP Deflate/SHA-256.
- APK SHA-256 `4aaf983c0d64dcf995e0af936c037fc141ea0067e5428e5e68f24e9128ea4757`, ZIP 45,157,775 bytes. Commit โค้ด `d7320fcb25971e61c7a8851c0906c5b5d0773b88`, tree `64c28cc29b1f468436a344e5d0a05f6fbe50cc2f`.

## 1.1.82 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1232 tests**, fail 0, error 0, skip 0.
- เพิ่ม 4 เทสต์: ขั้นภาษาไทยที่มี `verify_godot` และ caveat เรื่อง gameplay ปิดได้เมื่อมีผลจริง; ข้อความ provider ลำพังไม่ใช่หลักฐาน; ขั้นที่ขอทดสอบบนอุปกรณ์ยังไม่ผ่าน; ขั้นสรุปอย่างเดียวจบด้วยรายงานจริง. เทสต์ Managed session ใช้ provider/verifier จำลองและไม่ต้องให้ผู้ใช้สั่งต่อ.
- ไม่ทดสอบบนมือถือจริง ไม่ทดสอบกับผู้ให้บริการจริง ไม่แก้โค้ดเกมและไม่ push.
- APK versionCode 2083, ARM64, `com.orqen.harness`; ตรวจ apksigner (signer รุ่นแชทเดิม), zipalign 16 KiB, aapt และ ZIP Deflate/SHA-256.
- APK SHA-256 `7ab5bdb336b6fbd533d8414dcbd1e27476643b014133739582f75853ddb89942`, ZIP 45,154,278 bytes. Commit โค้ด `8ba1430e6692953a85e78f837c8af3fbcd8a74f1`, tree `acce61cde578ee888d8338efc35c3c1e0efd5cd2`.

## 1.1.81 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1228 tests**, fail 0, error 0, skip 0.
- 4 เทสต์ใหม่: provider/verifier จำลองทดสอบซ่อม JavaScript และ Godot จากการอ่านซ้ำ ตรวจซ้ำและปิดแผนเดียวกัน; ถ้ายังทำซ้ำให้หยุดพร้อม diagnostic; มีเพดานกู้ทั้งงานและไม่ใช้หลักฐานก่อนแก้เป็นผลปัจจุบัน.
- ไม่ได้ทดสอบบนมือถือหรือผู้ให้บริการจริง ไม่แก้โค้ดเกม และไม่ push. งานที่ไม่ผ่าน Managed file agent ไม่ได้เปลี่ยนในรุ่นนี้.
- APK versionCode 2082, ARM64, `com.orqen.harness`; ตรวจ apksigner (signer รุ่นแชทเดิม), zipalign 16 KiB, aapt และ ZIP Deflate/SHA-256.
- APK SHA-256 `53f4eab7c2cb6007a544c5e9cf519b682f0de8db536f62fd250fc94b355a66e3`, ZIP 45,153,975 bytes. Commit โค้ด `cb8edc17ebaac94723dda96e1aeb8d04893f00e4`, tree `d4e51223ea79ce01328e8b6e9ad744b0997a7c46`.

## 1.1.80 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1224 tests**, fail 0, error 0, skip 0.
- เพิ่ม 5 เทสต์: แผนเก่าขั้นที่สี่รอ syntax ของ `.gd`, ผลผ่านหมดอายุเมื่อไฟล์เปลี่ยน, ข้อกำหนด Python แยกจาก Godot, ไม่ใช้หลักฐานกับ gameplay/รากเกมอื่น และทดสอบสองขั้นติดกันผ่าน Managed session โดยใช้ hash ของชุดไฟล์คงเดิมหรือตรวจใหม่เมื่อไฟล์เปลี่ยนจนพบ parse error. Provider และตัวส่งผลในเทสต์ JVM เป็น fixture ไม่ใช่ผู้ให้บริการจริง.
- Godot 4.7.2 จริงบน Linux: โปรเจกต์ตัวอย่าง import และรันฉากหลัก 120 frames ได้; โปรเจกต์อีกชุดจำลอง parse error และ engine รายงาน `scripts/main_game.gd:1174`. ทดสอบแยกจาก APK; ไม่ใช่โปรเจกต์ของผู้ใช้ ไม่ใช่ Android UI/rendering หรือ gameplay.
- APK 1.1.80, versionCode 2081, ARM64, `com.orqen.harness`; ตรวจ apksigner (ตรง signer รุ่นแชทก่อนหน้า), zipalign 16 KiB, aapt, ZIP Deflate และ SHA-256 หลังแตก ZIP.
- SHA-256 APK `3a688911fb5f586e81f65cc4c471b5262fe2a06cb49fd401bc11eb0d9b8f1a8f`; APK ZIP 45,140,130 bytes.
- Commit โค้ด `de2da51e744ed91f312be7cbebc492eadd44b25e`, tree `de9b440dcbfb0165bd98b64ec876af2a30c1b433`; **ยังไม่ได้ติดตั้งบนมือถือจริงหรือใช้กับผู้ให้บริการจริง**; ไม่ใช้ GitHub Actions และไม่ push.

## 1.1.79 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1219 tests**, fail 0, error 0, skip 0
- เทสต์ใหม่ตรวจเวลาไม่รีเซ็ตเมื่อแบ่งช่วงข้อความ เปลี่ยนเวลาตามขั้นและไม่ข้ามเซสชัน; ผล tool ล้มเหลวถูกจัดเป็นปัญหาแม้ชื่อรายการบอก completed
- provider จำลองส่งข้อความสาธารณะก่อนเรียกเครื่องมือ → ได้เหตุการณ์อัปเดตแยก ไม่ปนกับข้อความสุดท้ายหรือ reasoning; ไม่แสดงข้อความซ้ำ/โค้ดในช่องอัปเดต
- คอมไพล์ UI 3 แท็บและทรัพยากร 6 คีย์ใน 8 ภาษา; **ยังไม่ได้กดทดสอบหน้าจอบนมือถือจริง** หรือกับผู้ให้บริการจริง
- APK 1.1.79, versionCode 2080, ARM64, package `com.orqen.harness`; ตรวจ apksigner, zipalign 16 KiB, aapt และ SHA-256 หลังแตก ZIP
- SHA-256 APK `ef37b3e4bc587b3f3d49b6eafeb5601589e62e06ebf370e01ddf7f806d8b3393`; APK ZIP 45,139,592 bytes
- Commit โค้ด `6b397f8d30afc5d1bcc6bba3581d4014fcc100fa`, tree `44956fc98c130afd45ac6e3145ac4c3b2ae6623f`; เอกสารผลตรวจเพิ่มหลัง build. ไม่ใช้ GitHub Actions และไม่ push

## 1.1.78 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1215 tests**, fail 0, error 0, skip 0
- ทดสอบด้วย provider จำลอง: หลังบันทึกไฟล์และคำตอบถูกตัด 4 ครั้ง งานเดียวกันย่อข้อมูลแล้วทำขั้นถัดไปเอง ไม่มีการเขียนไฟล์เดิมซ้ำ; preflight บริบทไม่พอลองประวัติที่ย่อหนึ่งครั้งและเก็บไฟล์เดิม
- เทสต์เดิมยังยืนยันว่าคำตอบที่ตอบไม่ครบไม่ถูกใช้ทำงาน, การกดหยุดและเพดาน retry ยังมีผล, และการรอเครือข่ายไม่ทำไฟล์เดิมซ้ำ
- **ยังไม่ได้ทดสอบบนมือถือจริงหรือกับผู้ให้บริการจริง**; ไม่ได้แก้การเริ่มงานจากแอปที่ถูก Android บังคับหยุด หรือพฤติกรรมของ provider ที่ไม่ใช่ Managed
- APK 1.1.78, versionCode 2079, ARM64, package `com.orqen.harness`; ตรวจ apksigner, zipalign 16 KiB, aapt และ SHA-256 หลังแตก ZIP
- SHA-256 APK `82be24fafd3a79100fd1777ef2f263d3bd33e2ebf36e454bcc220eac4e96d246`; APK ZIP 45,116,622 bytes
- Commit โค้ด `dc564215558137b36b70294dfb2934947cfd1a5b`, tree `13cdbf8d89247bef05b3dc84510911d62ecca04d`; เอกสารผลตรวจเพิ่มหลัง build. ไม่ใช้ GitHub Actions และไม่ push

## 1.1.77 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1213 tests**, fail 0, error 0, skip 0
- เทสต์แทรก Probe ในสำเนาโดยไม่แตะต้นฉบับ, เก็บ autoload เดิม, และไม่รับรายงานขาดหาย/ผิดโปรเจกต์/ยังไม่ครบเป็นผลตรวจ
- Godot 4.7.2 บน Linux เรนเดอร์จริงด้วย software OpenGL บน X display แบบ loopback จาก fixture ที่ export เป็น Android PCK: กด Start จำลอง ปุ่มตอบและฉากเปลี่ยน ได้ PNG ก่อน–หลังขนาด 480×320 ที่ต่างกัน; อีกเกมทดสอบตรวจภาพเกือบดำและรายงานไม่มีปุ่ม โดยไม่กดอะไร. คำสั่ง `python scripts/godot-visual-fixture.py --through-pack`
- คอมไพล์ Test Studio และ Android activity แล้ว; ตรวจ 26 คีย์ใน 8 ภาษาและตรวจสคริปต์ใน APK ตรงกับ fixture. **ยังไม่ได้รัน APK นี้บนมือถือจริง** หรือทดสอบเกมของผู้ใช้โดยตรง; Linux fixture ไม่ใช่การยืนยัน graphics driver หรือการสัมผัสบน Android
- APK `com.orqen.harness`, 1.1.77, versionCode 2078, ARM64, signer `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`; ตรวจ apksigner, zipalign, aapt และ SHA-256 หลังแตก ZIP
- APK SHA-256: `5db6416990f0e9f06004641262bcc2992349374c08a6035c24d381af3affa3ea`; APK ZIP 45,112,464 bytes
- Commit โค้ด `9563a785e61d256f13966782381342b1c2569312`, tree `b7f8f5be6a1acf67ffac2b9b017bd9109269494f`; เอกสารผลตรวจเพิ่มหลัง Build ไม่ใช้ GitHub Actions และไม่ push

## 1.1.76 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1210 tests**, fail 0, error 0, skip 0
- ทดสอบว่าโหมดสูงสุดทั่วแอปไม่ได้ให้สิทธิ์รัน Godot เอง ต้องได้คำอนุญาตเฉพาะเกม; เก็บตามรากเกมและโปรเจกต์ ไม่ข้ามเกม ยกเลิกได้และการลดระดับต้องไม่ส่งสิทธิ์เดิมกลับมาเอง
- เทสต์ Managed verifier จำลอง: โหมดเข้มถามแม้สถานะจำสิทธิ์มีอยู่ และเกมที่อนุญาตแล้วตรวจซ้ำหลังการแก้ได้โดยไม่ถามซ้ำ; ตรวจสถานะปฏิเสธและหลักฐานในแผนเดิม
- ตรวจทรัพยากรเมนู 22 คีย์ตรงกัน 8 ภาษา; คอมไพล์หน้าเล่น/ตรวจและเมนูใหม่ ยังไม่ได้กด UI จริงหรือรันเกมของผู้ใช้บนมือถือ
- APK `com.orqen.harness`, 1.1.76, versionCode 2077, ARM64, signer `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`; ตรวจ apksigner, zipalign, aapt และ SHA-256 หลังแตก ZIP
- APK SHA-256: `24506197682a6d7e015f2c129c53f45bb3d610ed8fccb3497de10427e3fba31c`; APK ZIP 45,089,800 bytes
- Commit โค้ด `aae8db1d113804b598011316a10c22855a1d606d`, tree `cea6ddd417de00bcf2c9557bfb1af6c85f9c41b7`; เอกสารผลตรวจเพิ่มหลัง Build ไม่ใช้ GitHub Actions และไม่ push

## 1.1.75 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1211 tests**, fail 0, error 0, skip 0
- ทดสอบ Managed session ลบไฟล์ตัวอย่างจริงใน workspace ทดสอบโดยไม่ขอซ้ำ และเปิดที่เก็บใหม่เพื่อกู้ไฟล์สำเร็จ; ทดสอบไม่อนุญาต path ข้ามโฟลเดอร์/ลิงก์/ไฟล์ป้องกัน/แฮชไม่ตรง และไม่เขียนทับไฟล์ที่สร้างขึ้นใหม่ขณะกู้
- ทดสอบว่าการตั้งค่าเดิมไม่ได้สิทธิ์เพิ่มเอง การตั้งใหม่ใช้กับทุกโปรเจกต์และลดระดับแยกโปรเจกต์ได้; ที่ลบและกู้คืนจริงคือ fixture ใน Workspace ไม่ใช่ไฟล์ของผู้ใช้
- ตรวจทรัพยากรเมนู 27 คีย์ตรงกัน 8 ภาษา; ยังไม่ได้ทดสอบหน้าจอยืนยันรหัสหรือปุ่มกู้คืนบนมือถือจริง
- APK `com.orqen.harness`, 1.1.75, versionCode 2076, ARM64, signer `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`; ตรวจ apksigner, zipalign, aapt และ SHA-256 หลังแตก ZIP
- APK SHA-256: `669cb4d00337b88d57f95a42ec77bfcda06e99410351f4f05fa3b2178fb1bd2a`; APK ZIP 45,090,733 bytes
- Commit โค้ด `596db674327c4818af031c051824ad59e962f7e8`, tree `6b520c3b5c42531851047fa9ae6acce32e5dfc8c`; เอกสารผลตรวจเพิ่มหลัง Build ไม่ใช้ GitHub Actions และไม่ push

## 1.1.74 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1207 tests**, fail 0, error 0, skip 0
- Regression จำลองงานหกขั้นที่ขั้นเดิมใช้ชื่อ `ตรวจสอบโปรเจกต์ด้วย verify_godot` และติดเงื่อนไข syntax: เปิดแผนเดิม รับผลจริงในทางเดินของเครื่องมือด้วย provider/verifier จำลอง แล้วปิดขั้นได้ทั้งตอน provider เรียกเครื่องมือเองและตอน provider สรุปก่อนตรวจ โดยไม่เขียนไฟล์เพิ่ม
- ทดสอบว่าปฏิเสธแล้วไม่เริ่มรัน ไม่ถามซ้ำในงานรอบเดิม และไม่ขึ้นข้อความว่าตรวจไปแล้ว; หลักฐาน headless ไม่ใช้แทน JSON, UI, APK หรือการเล่นจริง
- APK `com.orqen.harness`, 1.1.74, versionCode 2075, ARM64, signer `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`; ตรวจ apksigner, zipalign, aapt และ SHA-256 หลังแตก ZIP
- APK SHA-256: `154ff17b466a9751cb198ac4c2096431e5e9211335bcfb97bcdf07919fae5a61`; APK ZIP 45,069,108 bytes
- Commit โค้ด `11e4a2213de01d68e2956d793f7793f3b224e0b5`, tree `b366097e400a6869cacde9a22aae9817b6e66e60`; เอกสารผลตรวจเพิ่มหลัง Build
- ไม่ได้ทดสอบ APK นี้บนมือถือจริง ไม่ได้แก้ไฟล์เกมของผู้ใช้ ไม่ใช้ GitHub Actions และไม่ push

## 1.1.73 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1204 tests**, fail 0, error 0, skip 0
- งานจำลองเขียนไฟล์ขนาดใหญ่ 32 ไฟล์ต่อเนื่องโดยไม่เริ่ม session ใหม่ ไม่เขียนซ้ำ และยังผ่านทั้งการจำกัดคำขอและการย่อในหน่วยความจำ; ทดสอบคู่เครื่องมือไม่ครบ หลักฐาน native เดิม และผลอ่านล่าสุดที่ใหญ่เกินไป
- เทสต์ค่าโหมดทุกโปรเจกต์ การเลือกโหมดเฉพาะโปรเจกต์ทีหลัง และการขอสำเนาคืนค่าที่ตรวจแล้วก่อนแก้เฉพาะจุดอัตโนมัติ; ตรวจคีย์ทรัพยากร 19 คีย์ใน 8 ภาษา
- Android `com.orqen.harness`, ARM64, versionCode 2074, 1.1.73. signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f`; ตรวจ apksigner, zipalign, aapt และ SHA-256 หลังแตก ZIP
- APK SHA-256: `0eb7d58a2ed4310a599c1838a4ed0427e491e3c0ec84a1ae3d727de471828986`; APK ZIP 45,068,115 bytes
- Commit โค้ด `651e7c65edb21aedd5b38d526ac8dcb9e56b1aa1`, tree `c8fa4b08396c288b28622414d17f380b3d2d8335`; เอกสารผลตรวจเพิ่มหลัง Build
- ไม่ได้ใช้บัญชี provider จริง ทดสอบมือถือจริง หรือแก้ไฟล์เกมของผู้ใช้ ไม่ใช้ GitHub Actions และไม่ push

## 1.1.72 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1199 tests**, fail 0, error 0, skip 0
- ทดสอบโหมดสิทธิ์เดิมและขอบเขตการอนุมัติ Godot: ใช้ครั้งเดียว ยกเลิกได้ หมดอายุ ไม่ข้ามโปรเจกต์หรือแชต; เทสต์ Managed แบบจำลองตรวจว่าการอนุมัติล่วงหน้าเรียกตัวตรวจจริงของ flow โดยไม่ขึ้น prompt ส่วนโหมดถามทุกครั้งยังขออนุมัติ
- ตรวจไฟล์ข้อความ 16 คีย์ใน 8 ภาษา และคอมไพล์ Compose; ยังไม่ได้กดผ่าน UI, ใช้ provider จริง หรือรัน Godot จากปุ่มใหม่บนมือถือจริง
- APK 1.1.72 (2073), `com.orqen.harness`, `arm64-v8a`, signer SHA-256 `f3b8530b44eed3b889f855a30f638d201dfa886ba9935146a386c4b3e9b41b3f` ตรงกับ APK จากแชตก่อนหน้า; ตรวจ `apksigner`, `zipalign -P 16` และ `aapt`
- APK SHA-256: `faa068aeae5016dd0ca2f914b8ea7d936638fa5c5f11b01a18e12b94315e55d3`; APK ZIP 45,067,901 bytes ผ่านการทดสอบแตกไฟล์และตรวจ SHA-256 ของ APK ข้างใน
- commit โค้ด `fbe38e89afc0c03845217554dbf6a573aeb1bb2e`, tree `85540024d8a54249c12eb587328e6d61cf7f20dc`; เอกสารยืนยันผลเพิ่มหลัง Build ไม่ได้เปลี่ยนโค้ด
- ไม่ push และไม่ใช้ GitHub Actions ไม่แก้ซอร์สเกม

## 1.1.71 — Workspace Android build
- Gradle `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease` ผ่าน; **1,194 tests**, fail 0, error 0, skip 0
- Regression: แผนค้างชื่อไทยจากรายงานจริงกลับมาปิดได้ด้วย verifier ที่ส่งหลักฐานผ่าน; ทดสอบ flow managed ด้วย provider/verifier จำลอง, ผลเก่าหลังแก้ไฟล์หมดอายุ และไม่ข้ามผลเกมเพลย์/JSON/APK/การตรวจทั่วไป
- APK: `com.orqen.harness`, 1.1.71, versionCode 2072, ARM64, ลายเซ็นเดิม ตรวจ `apksigner` และ `zipalign`
- APK SHA-256: `e64239fb258e72305b19c7857a9ffbd653fc5ab7bb2373e2c9eb8c2af63c1ff5` ; commit ส่วนโค้ด `d84ec440648ffbf93a5166960417d17c720548ce`. เอกสารผลทดสอบเพิ่มหลังบิลด์ ไม่ได้เปลี่ยนโค้ด
- ยังไม่ได้กดทำต่อใน APK 1.1.71 บนมือถือจริง ผลเล่น/Headless บนมือถือที่รายงานด้านล่างเป็นของ 1.1.70
- ไม่ใช้ GitHub Actions ไม่ push และไม่เปลี่ยนไฟล์เกม

## 1.1.70 — Workspace Android build

- คำสั่ง Gradle: `:app:testOnlineReleaseUnitTest :app:assembleOnlineRelease`
- 1,191 tests; failures 0, errors 0, skipped 0. รวมเทสต์ตรวจ Fontconfig ที่หายแม้เห็น engine banner, การจำแนก parse error พร้อมไฟล์/บรรทัด และการตรวจฟอนต์ใน runtime เดิม
- Application ID: `com.orqen.harness`; versionName `1.1.70`; versionCode `2071`; ABI `arm64-v8a`
- โค้ดที่ใช้บิลด์: commit `b9b6367c8338f8cc2eeebedfbb849b0e9b3e1b27`; tree `94d2e693fca9a3044d22279bd318d8f72572b1ca` (ก่อนเพิ่มเอกสารส่งต่อ)
- APK SHA-256: `ebb243ce9e65dcd8276fe2782ad2f894375690af84e154a2714e0d0055166440`. ตรวจ `apksigner` และ `zipalign` แล้ว; ใช้ลายเซ็นเดียวกับ APK 1.1.69 จากแชต
- ไม่ใช้ GitHub Actions และไม่ push. ตัวเลขเทสต์นี้เป็นของ 1.1.70 ไม่ใช่ผลเทสต์แก้ ORQ-01

## Godot 4.7.2 — แยกหลักฐานตามสภาพแวดล้อม

| สภาพแวดล้อม | ตรวจแล้ว | ยังไม่ได้ยืนยัน |
|---|---|---|
| Linux Headless ใน Workspace | Kyzer Pixel จาก ZIP ของผู้ใช้นำเข้าได้, รันฉากหลัก 120 เฟรม, export และเปิด PCK กลับได้. สคริปต์ทดสอบเรียกตัวจัดการปุ่มเพื่อสร้างจอมเวท เข้าต่อสู้ พบมอนสเตอร์ 3 ตัว เปิดกระเป๋า/ร้านค้าและบันทึกเกม | ไม่ใช่การแตะจอ Android |
| Linux Headless: โปรเจกต์สั้นแยก | พบ parse error ที่ `main.gd:2` แม้ Godot คืน exit code 0; หลังแก้ฉากเริ่มและไม่พบ error | ไม่ใช่เครื่อง Android |
| Android ของผู้ใช้ (รายงาน 15 ธ.ค. 2026) | เปิดและทดลองเล่นจริง; Headless import + 120-frame smoke ผ่าน | ขั้นที่ 6 ในแผนยังค้าง (ORQ-01); ไม่ยืนยันทุกฉากหรือทุกเครื่อง |

การขึ้น `completed` ของเครื่องมือหมายถึงเรียกเสร็จ ไม่ใช่ผลเทสต์ผ่านโดยอัตโนมัติ เครื่องหมายผ่านจาก Headless ไม่ยืนยันการแสดงภาพหรือเล่นครบทุกฉาก
