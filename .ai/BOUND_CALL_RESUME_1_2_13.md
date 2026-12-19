# Orqen 1.2.13 — Project-call diagnostic consent and continuation

- In an explicitly Full project call, the exact originating chat's bounded, redacted tool diagnostics use the same consent as its short history, with the same live workspace, chat and provider binding. Other chats, Global Assistant and confirming modes do not inherit this. Diagnostic text remains untrusted and cannot authorize subsequent model-generated writes. No automatic permission escalation.
- A direct explicit spoken continuation such as “ทำงานต่อจากที่ค้างไว้” takes the project's local checkpoint path instead of having the model invent a new `project_start_task`. A valid interrupted checkpoint or eligible manually resumable failure must belong to the original chat and exact managed provider/model. The current user's work instruction is added to that existing task and shown in its chat; no private voice history is copied. No eligible checkpoint means no fresh task or deferred cloud replay. A generated proposal recognized as a continuation cannot open a new task from this call.
- Existing write, destructive-operation and runtime verification rules still apply. No claims about a particular website build or live provider execution.

## Handset checks still open
1. With a Managed project and two chats, run and interrupt a routine task in Chat 1. Enable the project's Full mode, call from Chat 1 and ask for tool diagnostics. Check that no second approval is shown and that only the bound chat is queried.
2. Say “ทำงานต่อจากที่ค้างไว้” and try again with one extra requested edit. Verify it updates the same saved task and visible work chat; the other chat should not change.
3. Try an already completed/no-checkpoint chat, changed provider/model, a pending cloud completion, and a lower permission mode. Check that there is no duplicate start or silent cross-profile resume. Confirm the normal destructive-action reviews remain.
