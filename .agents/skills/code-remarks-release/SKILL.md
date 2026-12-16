---
name: code-remarks-release
description: Prepare and publish a Code Remarks plugin release, or resume its develop-to-main promotion, signing, manual verification, GitHub release, and JetBrains Marketplace upload workflow. Use for release requests in this repository; creating this skill does not itself authorize a release.
---

# Code Remarks Release

Read the repository's current `AGENTS.md` and `Makefile` before acting. Follow their release order and Git approval requirements. Use English for release artifacts and include `AI=1` in every Make invocation.

## Establish the release state

Inspect the working tree, local and remote `develop` and `main`, current version, change notes, recent changes, existing tags and GitHub releases, and relevant PR status. Determine which stages are already complete from the repository, remote state, and conversation. Do not restart completed stages merely because the user resumes the workflow.

Check whether the version in `build.gradle.kts` already represents an unreleased increment. Reuse an existing appropriate increment; do not bump it again automatically. Marketplace does not accept a second upload of the same version. Update English `<change-notes>` in `src/main/resources/META-INF/plugin.xml` to match the changes since the previous release.

Keep both plugin change notes and GitHub release notes limited to changes: concise English descriptions of added, changed, or fixed behavior. Do not include test results, compatibility verification, signature verification, manual QA, or release-process details. Report validation separately in chat or the PR.

A request to prepare a release does not authorize GitHub or Marketplace publication. Use the user's actual requested scope and existing session authorization; do not ask again for actions already authorized. If the intent to publish is unclear, complete preparation first and ask before publication.

## Prepare in develop and promote to main

Create every new work branch from up-to-date `develop`. Prepare release source changes there, obtaining explicit confirmation of the exact branch name before creating or renaming it and of the complete Conventional Commit message before each commit. Prepare a concrete diff before asking. Never commit `.idea/workspace.xml`, signing material, or Marketplace artwork. Merge preparation through a PR targeting `develop`, with required checks passing and the branch up to date with its target.

For an authorized release, open or reuse a PR with head `develop` and base `main`, including all changes in `develop`. This is the only PR allowed to target `main`; do not cherry-pick only some development changes. Verify required checks and that `develop` includes current `main`. If branches have diverged, resolve through a work branch based on `develop` and a PR into `develop` first.

Merge the release PR with a merge commit, not squash or rebase, to preserve shared ancestry. Never push directly to either protected branch. If the release content is already merged, do not create an empty commit or PR. Check out the resulting exact `main` commit before building without overwriting unrelated working-tree changes. Confirm it includes the complete promoted `develop` tree. Build, sign, manually verify, tag, and publish from this `main` commit. Later changes to `develop` require a new promotion and verification before inclusion.

## Build and manually verify

Run:

```bash
make release AI=1
```

This runs checks, tests, Plugin Verifier, signing, and signature verification. Inspect failures and unresolved dependencies without weakening verification settings. Compatibility evidence applies to the installed IDE build only.

Signing uses ignored `.signing/` credentials and `PLUGIN_SIGNING_PASSWORD`. Never print secrets, include them in command arguments, or ask the user to paste them into chat. When the password is unavailable, perform useful unsigned checks with `make build verify-plugin AI=1` and ask the user to run `make release AI=1` locally, where it prompts privately. Do not leave an agent-controlled command waiting for a secret that the user cannot privately enter.

The signed artifact is `build/distributions/code-remarks-<version>-signed.zip`. Record its SHA-256 after signing. Ask the user to install that exact ZIP through Settings → Plugins → Install Plugin from Disk and verify the affected editor, Git Diff, tool-window, and copying behavior. Wait for an explicit successful manual-check report before publication. A successful build alone does not establish manual verification.

Preserve that exact archive for both destinations. Do not rebuild, re-sign, or clean it after manual verification. If the artifact or plugin source changes, repeat the relevant checks and manual verification before publishing. Copy the archive outside `build/` before any necessary clean.

## Publish the verified archive

Resolve the exact `main` commit containing the release. Check for an existing version tag or release before creating one. Use the repository's established tag convention, normally `v<version>`, and title `Code Remarks <version>`. Write changes-only notes to a temporary UTF-8 file and pass it with `--notes-file`:

```bash
gh release create "v<version>" "<signed-zip>" \
  --target "<verified-main-sha>" \
  --title "Code Remarks <version>" \
  --notes-file "<notes-file>"
```

Check the resulting release and attachment. If a tag or release already exists, inspect it and continue only the missing authorized stage. Never overwrite an existing version or tag blindly. After an ambiguous network failure, inspect remote state before retrying a mutation.

Then upload the same signed ZIP:

```bash
make publish-plugin AI=1 PLUGIN_ZIP="<signed-zip>"
```

This uploads only the explicit archive without building or signing. If `PUBLISH_TOKEN` is unavailable, give the user that exact command with the actual archive path so they can enter the token privately in their terminal. Do not request the token in chat. Preserve the archive while waiting and resume from the upload result.

Report the GitHub release link and Marketplace upload status separately. A successful upload is awaiting JetBrains approval; do not claim public Marketplace availability without evidence. If a stage remains blocked, state the completed stages and the single concrete next action.
