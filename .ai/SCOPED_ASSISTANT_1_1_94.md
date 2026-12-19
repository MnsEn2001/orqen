# Orqen 1.1.94 — Global / Project authority

Built on the SHA-256-verified 1.1.93 Source ZIP. The assistant shares the existing provider
adapters, approvals, memory and activity UI. A call captures an owner, workspace and provider
route at entry; neither the model nor tool output can widen it.

| Area | Implemented | Still limited / not implemented |
|---|---|---|
| Project execution boundary | Filter schemas and recheck access before use and after review. Project/chat/provider/scope pins are enforced. Project-initiated changes enter the existing Managed file executor, with path checks and an explicit file-tool allowlist. No general Terminal, MCP, Skills, package install, Godot scripts, builds, or Global-setting routes in that lane. Stop proposals require the observed run ID. | This is app enforcement, not a kernel sandbox for arbitrary code or all app processes. Legacy/project CLI sessions cannot be resumed from Project Call under a new scope. File-only jobs end unverified until checked separately. |
| Global coordination | Exact project/chat dispatch. Off-screen eligible work can enter a private persistent queue with a pinned previous Managed destination/provider/model/workspace. The host waits for compatible capacity and authorization, marks a claim before starting, supports exact queued cancellation, and does not replay ambiguous claims after restart. Foreground work reuses the regular chat pipeline. | App host must be alive to drain. A destination without a prior valid Managed pin is not guessed. No new off-screen checkpoint replay, no steering into a strict secondary runner, and no test/build automation on the scoped file lane. |
| Workspace evidence | List and metadata, exact excerpt, source/symbol lookup and outline with bounded pages. Repeated file-descriptor-relative NOFOLLOW reads verify each file revision and digest before returning an excerpt during work. No raw binary, protected paths, or symlink traversal through these read tools. | Not an atomic multi-file snapshot. Read fails closed if secure directory streams are unavailable or the file changes. No new Git-history/diff, dependency semantic graph, or multimedia inference APIs. |
| Tool diagnosis | Fetch exact chat tool receipts, page retained history and filter by tool, outcome, observed runtime session, time, category and relative file hint. Parallel work persists real runtime events and keeps unknown outcomes distinct from success. | Not a raw log dump; categories/status codes are inferred from recorded text, not new verification. Not every bridge provides IDs or errors. |
| Global settings / Android | Typed settings schema with current/default/choices and review requirements for supported keys. Local clock, zone, battery, charging, coarse connectivity/storage. Explicit review can hand a calendar draft or settings screen to Android without new calendar or contacts permissions. User saves the draft. | No automatic calendar read/write, invitations, alarms/reminders, personal phone data, or every settings key. No actual Android editor handoff verified on handset. |
| Browser, MCP, Skills | Existing public read and consented Project browser diagnostics; existing Global MCP checks/config review and Skills install/review/enable are preserved. Project cannot reach Global MCP, Skills, device, or app settings even at Full access. | No new authenticated browser automation or arbitrary MCP tool execution. Full MCP/Skills lifecycle and safe Project-specific extension execution remain unimplemented. |
| Audio, UI, context | Retains 1.1.93 waveform, call controls and audio guard. No UI model calls. Separate scope usage keys and bounded adaptive turns; source retrieved on demand. | No actual Apexie comparison, no aggregate per-task billing claim. Device audio, layouts, and Thai conversational behavior were not verified on a handset. |

## Device acceptance (not run in Workspace)

1. From Project Call with Full access, try the same project and then another project,
   app settings, personal data or MCP. Try a model change or stale workspace while an
   approval is open; no stale authorization should be used.
2. In two disposable projects with distinct Managed providers, pin each destination
   through its regular chat. Test enqueue, cancel, capacity release, correct destination
   model, running vs unverified end, and no duplicate start after a simulated app restart.
3. Confirm a stable source read has a revision; inspect a changing file and a symlink.
   Compare paginated tool results against actual emitted receipts.
4. Test a Global calendar draft with explicit time offset. Denial must launch nothing;
   approval hands off to Android; the user must save it. Test provider changes in review.
5. Verify actual phone calls, mic idle, barge-in, Bluetooth, retained waveform and continued
   project execution after hanging up or closing the call UI.
6. With an authorized test Apexie profile, follow the matched billing protocol in
   APEXIE_BENCHMARK.md; compare actual charges rather than guesses.

See VERIFICATION.md for what the Workspace actually ran.
