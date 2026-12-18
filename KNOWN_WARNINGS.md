# Known warnings

This file records warnings we deliberately leave unresolved, with evidence, reasons, and conditions for revisiting each decision. A recorded warning is not a suppression or a claim of runtime compatibility.

When adding an entry, include the warning, affected plugin and environment versions, source location, reason for deferral, and a concrete review trigger. Revisit entries when upgrading the minimum platform or preparing a release. When fixed, move the entry to the resolved section and record the fix and its release version once known.

## Deferred

### FileEditorManager synchronous editor opening

- **Warning:** deprecated usages of `FileEditorManager.openFile(VirtualFile, boolean)` (1) and `FileEditorManager.openTextEditor(OpenFileDescriptor, boolean)` (1).
- **Reported for:** Code Remarks 0.1.1 on IDE 2026.3.2 EAP, build `263.9005.22`, in compatibility verification reported by the user. Not reproduced locally against that build.
- **Source:** [RemarkNavigation.kt](src/main/kotlin/io/github/wursta/coderemarks/ui/RemarkNavigation.kt), in `showSnapshot()` and `open()`.
- **Current behavior:** opens a read-only saved snapshot, or navigates to the original file and selects the remark's lines.
- **Why deferred:** the plugin supports platform `261+`. In the locally inspected PhpStorm `PS-261.22158.283` API, `requestOpenTextEditor` is absent and `requestOpenFile(VirtualFile)` returns `void`. The newer API returns `CompletableFuture<FileEditorComposite>` and uses `FileEditorOpenRequest`. Direct migration would break binary compatibility with the current baseline. The newer replacement APIs are also marked `Experimental`.
- **Decision:** retain the existing calls for now. Do not suppress verifier findings or replace them with internal APIs solely to remove warnings. JetBrains states that the deprecated methods are not planned for removal anytime soon; this does not guarantee future compatibility.
- **Revisit when:** the minimum platform is raised, the replacement APIs stabilize, or a supported IDE removes or breaks the existing calls. If earlier migration becomes necessary, evaluate a version-specific implementation and verify it against both `261` and the target newer platform.
- **Validation needed for migration:** Plugin Verifier on the baseline and target IDE builds, plus manual checks of navigation, focus, selected lines, and read-only snapshots.
- **References:** [FileEditorManager API](https://github.com/JetBrains/intellij-community/blob/master/platform/analysis-api/src/com/intellij/openapi/fileEditor/FileEditorManager.kt), [JetBrains discussion of migration and API stability](https://platform.jetbrains.com/t/cant-migrate-from-fileeditormanager-openfile-virtualfile-to-requestopenfile-virtualfile/5298).

## Resolved in source

### HelpTooltip title overload

- **Warning:** deprecated usages of `HelpTooltip.setTitle(String)` (2).
- **Reported for:** Code Remarks 0.1.1 on IntelliJ IDEA 2026.1.5.2 and IDE 2026.3.2 EAP (`263.9005.22`).
- **Fix:** use `setTitle(Supplier<String>)` in [PanelShortcuts.kt](src/main/kotlin/io/github/wursta/coderemarks/ui/PanelShortcuts.kt) and [RemarksPanel.kt](src/main/kotlin/io/github/wursta/coderemarks/ui/RemarksPanel.kt).
- **Validation:** `make test verify-plugin AI=1` passed against local PhpStorm `PS-261.22158.283`. The reported IDEA and EAP builds have not been verified locally; manual tooltip checks remain pending.
- **Release:** not yet recorded. The published 0.1.1 archive still contains the original calls.
