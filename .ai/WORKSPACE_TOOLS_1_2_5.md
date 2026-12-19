# Orqen 1.2.5 — Workspace tools dropdown

- `ProjectsScreen` places a four-square tools icon in the trailing area of the Workspace top app bar. A labelled dropdown replaces the four persistent floating shortcuts, keeping cards unobstructed when the menu is closed.
- `WorkspaceToolsMenu.kt` exposes Global AI chat, Global AI call, Browser/Preview, and Terminal. It closes before invoking the existing app-level route. No project is selected or changed by opening the menu.
- Existing independent chat and call routing, call permission flow and in-call floating capsule remain. The tools icon shows a small pulsing badge only for an actual Global Call, and the call menu item says to return to the current call. Project-scoped tools are unchanged.
- Handset checklist: scroll the project list under a closed menu; tap the four-square icon and check all four labels, outside tap and Back dismissal, each destination, the running-call badge, and reopening the same in-progress call. Also check narrow portrait and large font sizes.
