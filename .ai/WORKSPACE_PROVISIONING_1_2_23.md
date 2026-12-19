# Orqen 1.2.23 — Create and import projects while other work runs

Base: shipped Orqen 1.2.22, revision `7fef3eb0f1a1e9d17775ea9b5a9ab6b8ce25cf36`.

- From Projects, create a General, Web, Android or Game workspace, import a ZIP, or clone from the GitHub picker or a Git URL without first stopping work in another project. Creating/importing a project does not consume an AI lane.
- New files go into a fresh workspace by project UUID (ZIP extraction has separate staging before confirmation). Git clones use their own temporary guest mount name and do not configure the running agent's workspace or bind its bridge. Existing GitHub authentication and clone restrictions still apply.
- Only a finished creation/import is added to the project list. Assign the final unique workspace slug when it is registered, even if someone creates a same-name project while the download is in flight. An asynchronous result does not replace an open project chat.
- Open the created project in its separate project chat when the primary workspace is occupied. Existing compatible Managed API lanes use the selected project's own provider and folder, subject to capacity and existing approvals. The running primary project remains selected for its own work. Explicitly created empty projects no longer disappear on ordinary Back; unused empty Quick projects still clean themselves up.
- Only one ZIP/Git import is in progress at once. Native CLI, shared Terminal/build/Git tools and Swarms are not newly made independently concurrent by this release. See VERIFICATION for evidence and handset boundaries.
