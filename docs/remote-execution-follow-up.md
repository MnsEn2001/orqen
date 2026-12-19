# Remote execution and managed plan follow-up (1.1.66)

## Baseline

The archive baseline is the delivered Orqen Harness 1.1.65 tree
`9c21f0f8f1f3537ec4007d4046e766f2f074869e`, package `com.orqen.harness`.
The observed EnJirad/Orqen-Harness main at `f4eb3ecd71e01f69a33fa13ca1c5c035ddd46549`
does not contain the Kotlin managed-session entry point for this app. Do not replace
that branch with this archive or force unrelated history.

## Behavior

* Managed work records an external verification dependency instead of using the
  incomplete-plan retry loop when a Godot smoke check cannot run. A structural
  check or a completed tool call never supplies headless test evidence.
* A typed runtime failure reopens the waiting step for repair; only exact,
  workflow-validated smoke success supplies the headless evidence. This does
  not certify device behavior or an APK.
* Live owner steering can explicitly cancel a numbered unsettled step with
  `cancel step 2` or `ยกเลิกขั้นตอนที่ 2`. The model's work-step tool cannot
  use this authority. Completed steps stay complete.
* A requested, real tool group remains available across exchanges until the
  group changes or the step advances. Re-requesting the same group cannot
  stand in for tool evidence. Availability remains independent of approval.
* In Game Builds, a deliberate native dispatch fallback is offered after
  waiting for the push-triggered run. It checks the selected repository,
  immutable managed workflow, push receipt, clean workspace, branch head,
  and existing exact-commit runs. It never stages or pushes files. A durable
  receipt prevents reposting after acceptance or uncertain response.
* The app recognizes GitHub's account-disabled response as an external
  blocker, not a branch/code failure. The account owner can contact GitHub
  Support; software changes cannot override that restriction.

## Boundaries

This patch is not the complete multi-platform orchestrator described in the
upgrade request. Existing Android offload, automatic repair and artifact
validation are reused and kept separate. The Godot native fallback is
user-initiated; it is not a new hands-free commit/push/repair/build loop.
Background recovery preserves the waiting journal and requires an explicit
resume; no live GitHub or physical-phone test is claimed. Web/backend/native
CLI verification are not automatically routed by this change. A GitHub
run can be associated with the result only once exact commit and workflow
identity have been confirmed; a dispatch response is not build evidence.
