# Orqen 1.2.20 — Independent project Files, chat attachments and live cards

Base: shipped 1.2.19 source SHA-256 `2061447d0128a8b9b652bb34ab53e2c210080ee28c2c6a2776546afbf167c5a9`.

## Behavior
- While the primary project is running, another project has Chat and Files tabs. Files uses the existing tree and text preview, but directory loads and previews take the explicit project ID and never switch the main runtime's root. Opening a binary file in another installed viewer is an explicit local action. The concurrent explorer does not expose working-looking controls for file mutations, exports or analysis that require the full workspace.
- The normal `+` tool-picker, camera and attachment chips appear in the concurrent Work chat. Imports reuse existing app attachment type and size limits. Pending attachments are stored by project + chat, save into that project's selected working folder, and are only consumed after admission. The run adds the attached workspace references to its own prompt and message, not another run. ZIPs use the existing bounded reader. Attaching an image does not claim the selected Managed model can automatically see it.
- Project cards use owner-checked live run and tool events, show a spinner for working states, elapsed time where start information exists, and the current file operation and relative path when the runtime reports them. Completed or unrelated tool receipts cannot appear as current activity. No model requests are used by these indicators.
- Existing provider/model pins and same-provider review remain. Different providers do not need sharing consent. Concurrent capacity remains one primary plus two Managed API lanes, one writer per project; additional native CLI instances are not added.

## Manual acceptance on Android (not run in the build workspace)
Start A and B with different API profiles. In B, select a text file and check that only B's draft receives it. Switch between Chat and Files, inspect a nested file, send the attachment, and check that A's task and connection continue unchanged. Go to the project list and check that each active project shows its own timer/current file. When A stops, its card must stop spinning while B stays live. Try a shared provider and confirm that declining does not submit or discard B's draft.

See [verification](VERIFICATION.md) for automated and package evidence.
