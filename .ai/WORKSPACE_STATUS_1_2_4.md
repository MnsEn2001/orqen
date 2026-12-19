# Orqen 1.2.4 — Calm workspace status

- Previously, the card background and border inherited each status accent, so a single failed task made the entire project look broken.
- `ProjectWorkAppearance.kt` preserves a neutral card and border for failed, queued, paused, review, and completed states. Only work in progress has a gentle mint tint. A compact badge provides a text label and icon; only the failure icon uses the error color. The workspace active-work banner uses the same badge.
- `OrqenApp.kt` uses the new visual policy; existing project ownership, task statuses, project toolbar and deletion confirmations are unchanged. Failures are not hidden or relabelled as successes.
- Handset checklist: open a workspace with one failed project and one live run in light/dark themes; verify only the running card is tinted, the failed task has a label and small warning, and tapping both projects, menu and deletion safeguards work.
