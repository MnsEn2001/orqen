# Orqen 1.2.21 — Shared workspace navigation and evidence-based unfinished badges

Base: shipped 1.2.20 Source ZIP SHA-256 `7284dae928767babc2cb16e98330925bdcaa5d148555877b35afa06d528306aa`.

## Workspace
- Primary and concurrent project views use the same workspace heading and bottom Chat / Files / AI Status navigation. The workspace tools menu, project category icons, chat switcher and project permission selector use the existing components. Concurrent Chats still have their own provider/model selection and attachment directory.
- AI Status receives a fresh view state from the selected project/chat only. It receives live plans, actual tool receipts, approvals and files with verified writes. The changed-file list opens the scoped Files viewer; it does not claim to have a reversible native diff or offer undo for work it does not own.
- The Browser opens the selected project's tabs and bound workspace without retargeting the primary agent. Shared cookie clearing is not exposed in this concurrent view. This is not a separate browser-account container.
- Shared runtime tools (Terminal, Swarms, APK/Godot and GitHub configuration) have an exact project/chat handoff to the full workspace when it is idle. The handoff is an explicit tap, does not cancel another project's run, and never executes a command merely from opening a tool. The same per-provider limits and two extra Managed API lane cap remain. Separate concurrent native shells/builds were not added.

## Project card badges
- An old run error, generic interruption, or old build failure by itself no longer shows “unfinished work” on a project card. Existing details remain available in the relevant chat/workspace.
- Show a continuation badge for unresolved plan steps from the newest checkpoint of an exact project/chat, or an actual unsettled Managed plan in a concurrent run receipt. A completed/abandoned checkpoint cannot be reclassified as pending from an older plan. Queued and actively running work remain distinct.
- A project can still show unfinished work if a **different chat** in it has a newer, genuinely unresolved plan.

See [verification](VERIFICATION.md) for automated verification and physical-device limitations.
