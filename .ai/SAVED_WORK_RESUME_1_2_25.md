# Orqen 1.2.25 — Stop/save and explicit Resume

Base: exact shipped 1.2.24 Source ZIP SHA-256 7f69ec0402dc52e29cdc85c825c1cf9636054e79dc60854ba8c6998c8c5184dd.

- Stopping a normal live model attempt saves its exact task/chat checkpoint before teardown, preserves files and plan/operation evidence, and does not automatically restart it. The host also checkpoints a host-owned run it stops without the screen. Explicitly abandoned/cancelled records and stopped build/team workflows retain their existing policies.
- A saved/resumable task has a separate Resume button above the composer even with draft text or attachments. An explicit Resume can make a new bounded attempt after the automatic retry budget is exhausted. It is not allowed to turn a completed or cancelled task or a known build stage into a model replay.
- Resume requires the original project, chat, task, compatible provider/model/profile and, for newly stored tasks, the selected workspace root. The previous host must settle before a new attempt starts. The existing recovery watchdog and bounded provider retry handle transient failures; neither retries forever nor silently repeats uncertain operations.
- New normal parallel DeepSeek Harness API conversations save task checkpoints and use the same per-task managed mutation ledger. They can continue in the primary workspace when idle, without a second user bubble, provided the target still matches and the recorded file operations are settled. Manual review remains necessary for ambiguous effects. Old parallel runs with no checkpoint, old cancelled records, native/assistant-restricted secondary flows and shared tool concurrency are not retroactively changed.

## Android acceptance (not run here)
Start a multi-step AI edit, wait for a verified file write, tap Stop, leave the chat and reopen it after a restart. Verify the button is visible alongside a draft, tap Resume, and confirm the same task/plan and already applied files are retained. Test a transient network failure, a changed provider or folder, an exhausted retry budget, and a blocked in-flight mutation. Repeat for a newly started compatible background API run when the shared lane is idle.
