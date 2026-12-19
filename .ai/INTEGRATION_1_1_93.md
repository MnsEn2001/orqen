# Orqen 1.1.93 — scope, rollout, and verification

Base: the delivered 1.1.92 Source ZIP, verified by SHA-256. No rollback, no provider
substitution, and no rebuild of the existing Agent/permission stack.

| Area | Integrated | Limit / verification boundary |
|---|---|---|
| Voice and typed assistant | A bounded budget adapts to tool progress, blocks repeated operations and stops, checks approvals again. Read approved text excerpts, selected chat history, and actual tool-activity receipts using exact project/chat IDs. The diagnostic tool distinguishes losing a tool, pending work, and unknown results; it never executes a project tool. Read and change supported local settings; enable/disable an installed skill by exact name preserving its scope and verify the value. | Off-screen work uses the existing isolated lane; duplicate-provider/busy/unsupported restrictions remain. Checkpoint resume requires the currently selected Managed work chat and a pinned task ID. No silent restart of old or off-screen tasks. No arbitrary MCP tool execution, automated installation from untrusted sources, or complete Skill lifecycle. |
| Browser | A per-use review binds diagnostics to an existing project tab and navigation. Can inspect WebView console error categories, HTTP status summaries, renderer and page error state, without initiating a new request. | Passive only, including on an already signed-in WebView. No DOM export, login flows, clicks, requests, form inputs, credential/session material or raw logs through this new tool. These are recent observed browser callbacks, not a complete trace. |
| Adaptive intelligence | Verified-content revisions reuse declaration metadata from private persistent storage. Batch search stays bounded; cache is disposable and not a source of authoritative file text. Soft budget adjusts to recent complexity; provider cache-token observations and optional configured rates inform the keep-prefix decision. An optional fixed catalogue allows matched experiments without changing execution permissions. | Incremental declaration index is advisory, not an AST; changed bytes must still be read. Estimated compaction economics are not provider billing. Dynamic groups remain default. Stable vs dynamic and changes in actual spend are unverified. |
| UI | Compact provider cards and expandable advanced settings. Shared composer rows and scoped API model selection in main assistant and project chats. Wider real microphone RMS trace. | Android TTS speaking remains state-only without reliable synchronized amplitude. Physical mic/layout and accessibility behavior still need testing. |
| Voice audio | Recognizer timeout/no-match now parks without automatically reopening the mic. Tap the mic after silence. Orqen pauses its recognizer and stops its TTS if Android reports unavailable focus or an external call/audio mode; stale callbacks are invalidated. Existing audio route and silent call notification retained. | Notification and recognition sounds are different. No global media or ringer volume changes. A manufacturer-provided recognizer can still chirp when deliberately started. |

## Device acceptance steps (not executed in Workspace)

1. On a test handset, open the same project on the same API profile. From main assistant
   choose another model, confirm Project Chat keeps its own selected model, then send a test
   prompt in both. Repeat on Dark Mode and large font.
2. Expand a project activity and a tool receipt, run a failing check, collapse and reopen the
   page. Confirm the expansion state and error indicator remain scoped to their chat/turn.
3. Start a deliberately authorized test work item; speak over playback, confirm playback
   stops, and then hang up. Confirm the runtime/deferred task keeps the correct run ID.
4. Leave the call listening without speaking long enough for the recognizer to close. Check
   that it does not restart every few seconds. Press the microphone to re-enter listening.
5. With someone who agreed to test, use real incoming/outgoing telephone calls with Orqen
   previously listening and previously speaking. Confirm the Orqen microphone and playback
   stop, do not resume automatically, and the other party hears no Orqen response. Check
   speaker, earpiece and Bluetooth routes separately. Do not treat a JVM pass as proof.
6. For Apexie compare the same trusted fixtures on all three versions, same profile and exact
   GPT-6.2-Astra model. Use the [benchmark protocol](APEXIE_BENCHMARK.md); actual paid tests
   require an authorized test account and actual per-attempt billing.

Build and handset/Apexie evidence are kept separately in [VERIFICATION.md](VERIFICATION.md).
