# Orqen 1.3.1 — Companion Dashboard

This is the UI follow-up to the personal assistant in 1.3.0. It does not replace the Android, Godot, web, and general workspace runtimes or change the provider tool permissions.

## Navigation and behavior

- Home is the default root destination after the existing onboarding/runtime checks. The bottom bar has Home, Chat, and Projects. Settings and the goal center open from the top bar. Back from a goal/settings/agent subpage returns to its previous root tab; back from a project workspace still uses its existing owner-aware path.
- Home shows today's date in the configured locale, a greeting, active saved goals, waiting goals due on the current local calendar day, and actual review/overdue attention count. Goal storage failure displays an unavailable state rather than invented zero counts. The goal rows open the existing goal center with reminder, monitor, scheduled project-work and memory actions.
- Recent project activity uses the actual project ID, saved category, recorded update time, current scoped primary/parallel run evidence, queued task and unfinished plan state. Projects with live work are prioritized; there is no fake completion or example project. The full Projects tab retains the existing GitHub account filters, create/import, rename/delete, update, tool and project actions.
- Home and Chat have one shared global text draft and selected document. A Home send navigates to Chat only after local turn admission. The ViewModel owns the single typed-turn coroutine, not either composable. Changing tabs or entering another project does not cancel or resend that admitted turn. Explicit stop still cancels; storage/host process death does not guarantee resumption of an arbitrary global text call. Pending global text tool review is shown at the root, not duplicated per composer. Provider/model selection uses its existing Global scope and access rules.
- The compact composer has the real text/JSON file picker, assistant access, provider/model selector, global call, send/stop controls. Chat suggestions populate editable draft text without sending or approving actions. The floating global-call UI and independent call provider settings remain unchanged.
- New root destinations have default blue accents (#2A6FD6 / #4FA3E3, contrast-adjusted), existing explicitly saved palettes take precedence. Workspace chat/file/build screens retain their original styling. New UI labels have English and Thai translations; other locale settings use existing English fallbacks for the new keys.
- Build and signing are performed separately from this source code. No GitHub push, remote release, credential export, device data migration, or signing key change. See VERIFICATION.md for actual results.

## Acceptance checks
1. Cold startup with existing projects; Home/Chat/Projects are reachable without changing the selected project provider.
2. On empty data, all counts reflect the actual ledger. Today uses local timezone day bounds; review/overdue goals surface in the goal center, not as fabricated successful actions.
3. Type on Home, open Chat, verify the same draft. Submit once; switch tabs or open another project while the turn runs; observe the same ongoing request and return to its transcript. Stop explicitly to cancel. Confirm actual completed/blocked status is derived from the existing tool records.
4. Switch Light/Dark and custom accent settings, verify title/actions/compact composer remain usable on a narrow handset with the keyboard shown. Open project management, import ZIP, GitHub account selection, Settings, Agent providers, Memory, Browser, Terminal and global AI Call.
5. Verify startup, goal and queue behavior with tests. Handset touch layout, provider behavior and Android background timing still require physical-device testing.
