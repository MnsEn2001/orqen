# Orqen 1.2.24 — One card per project with its live work

Base: exact 1.2.23 Source ZIP SHA-256 33ee6996804274b038ad207715886422da52e6de1b8afc6f6a3e720e229a87ad.

- No extra active-project banner above “Your projects.” Each card keeps its name and type in the header, with a full-width status strip below when relevant. The current action is at left and elapsed time at right. Repository and other project metadata are secondary. The notification settings shortcut remains in the working owner's menu when needed.
- The strip uses current, project-owned events: filename/operation, known tool actions, provider phase and actual Android or GitHub build stage. Local/cloud builds have their own timer. A failed cloud poll is not presented as a newly confirmed stage. Missing evidence falls back to generic status.
- No model requests, provider admission, scope, or permission changes. The spinner is distinct from queued, interrupted, or approval states.

Manual Android acceptance (not run in the build workspace): start a file task and a build on different projects. Return to the project list and confirm one card per project, changing independently. Finish one and check that only its card stops spinning. Check narrow width, large font and both themes.
