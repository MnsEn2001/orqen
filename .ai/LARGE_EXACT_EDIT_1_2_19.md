# 1.2.19 — Targeted edits to larger local source files

Based on the verified Orqen 1.2.18 source ZIP, SHA-256 `999d4d26b909898a506f474408723495f6793b64c5ba6b97e19a511e7711b803`.

## Why it stopped
`read_file` can return a bounded excerpt from a large file, but `edit_file` used the shared 96 KiB whole-text cap for loading and saving the file. Preparation exceptions were made generic by the Managed tool dispatcher. A roughly 191 KB TSX page could therefore be read repeatedly but never reach the edit action. `ORQEN_MANAGED_PLAN_INCOMPLETE` was the outer result, not the cause.

## Fix
- `ManagedProjectTools` independently bounds exact local edits in ordinary, recoverable UTF-8 source files to **512 KiB**. The edit still requires exactly one old-text match and publishes only after validation. Existing full-read, full-write, copy, deletion and protected/config paths retain the former limits and guards. The model receives only bounded excerpts, not the whole file.
- The save path verifies the current bytes before the atomic replacement and checks persisted bytes afterward. The mutation ledger and private workspace recovery can verify and capture the larger supported files without increasing the total backup quota.
- The Managed tool dispatcher reports fixed, safe errors for unsupported target/encoding, size, missing/ambiguous anchors, and stale content instead of hiding these reasons behind “Invalid operation.” Permissions and protected paths are not bypassed.

This does not edit the DropWay project itself. Resume the existing plan in its original chat and inspect the saved helper before editing the page. `check_syntax` does not provide a TypeScript/TSX or Next.js project check. Actual web lint, type check and build require the website workspace and its project toolchain.
