# 1.2.33 — Direct folder upload in Project Files

In a project, open **Files → ⋮ next to the destination folder → Upload folder**. It appears directly below **Upload files** in the full Files view. At project root, use the Files **+** menu. Choose the source in the Android folder picker and tap **Use this folder**. For example, selecting a source called `cave_fang` from the menu of `assets/monsters` creates `assets/monsters/cave_fang`. This does not create a chat attachment. A name collision appends a suffix without touching the existing directory. Chat's existing **+ → Upload folder** remains a separate option.

The picker binds the project ID, configured root and relative parent to its result. The app validates the registered workspace and destination before publishing a locally staged tree. Recursive copy preserves nested directories, files and Unicode names; the existing maximum is 10 GiB / 50,000 items / 32 levels, subject to device storage. Protected entries are skipped and unsafe paths rejected. The selected project must be idle; a separate project's AI work does not itself block the folder action in the concurrent workspace Files view. Other concurrent file-operation restrictions were not changed.

Code: `OrqenApp.kt`, `MainViewModel.kt`, `WorkspaceFolderImport.kt`, and Files string resources. See VERIFICATION.md for tests and device limitations.
