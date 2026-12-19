# Orqen 1.2.18 — Parallel Work chats

Base: the shipped 1.2.17 source ZIP, SHA-256 `4608dba2666f2028a2ec3f47544af4536c8fbe37fcde55bc977b7ccf01077806`.

## Workflow
1. Start a task in project A and go back to the project list without stopping it.
2. Open project B's Work chat. Its regular text composer is available, rather than a read-only history label and a separate launch form. Select a configured compatible API provider/model for B or keep B's existing selection.
3. When a provider is already used by another running project, the picker or Send asks to share the provider. Dismissal does not submit or replace the draft. “Choose another provider” opens the provider list. The confirmation only covers the shown destination and currently matched runs. A different provider can start without this confirmation. The same provider with a different model can still share limits.
4. A third project may run through the second extra lane if one is still available. Full capacity leaves the draft editable and does not replay it or claim it has started. A new explicit Send is required once a slot is free.
5. Reopen the original chat to see the command, live answer and approvals. A chat's stop control affects its own run. Project cards use their respective snapshots. The full workspace can be opened once its shared runtime is idle.

## Implementation and limits
- `MainViewModel`: resolve each project and chat's own configured route at admission, recheck provider sharing, do not switch the primary run, and use the exact project/chat for status, stop, diagnostics and message storage.
- `ParallelProjectWork`: primary plus **two extra Managed API lanes**, maximum one writer per project; reserve each lane atomically, reject overlapping canonical workspaces, keep execution/approval/job state per run, separate output and telemetry by project/chat, retain voice completion evidence for the existing queue. Stops release an executing lane only after the worker exits.
- `ParallelProjectWorkService`: shared foreground notification follows a live lane; finishing or stopping one lane does not stop the others.
- `OrqenApp` and `ChatModelSelector`: reuse the chat composer and searchable provider/model dialog; show live replies and existing approvals in the owning chat. No attachment upload, shell, Git/publish, APK build, browser automation or extra native CLI lane was added to the concurrent chat. Native account runtimes such as Antigravity still use the primary runtime; use a supported Managed API binding for extra lanes. Existing browsing/primary workspace capabilities are not changed. Parallel project permissions are not widened.
- This is bounded concurrency, not an unlimited queue or a guarantee against Android process death, memory limits, or upstream rate limits.

See [verification](VERIFICATION.md) for the release evidence and device boundary.
