# Repository Guidelines

## Project Structure & Module Organization

Code Remarks is a Kotlin plugin targeting IntelliJ Platform 2026.1 and newer (`261+`). Source lives in `src/main/kotlin/io/github/wursta/coderemarks/`: core models, persistence, settings, and Markdown export are at the package root; `editor/` handles selections and actions; `ui/` contains Swing panels and presentation logic. Plugin registration is in `src/main/resources/META-INF/plugin.xml`. Tests mirror the packages under `src/test/kotlin/`, with fixtures in `src/test/resources/`. OpenSpec requirements and archived changes live in `openspec/`.

## Build, Test, and Development Commands

Use the Makefile targets, which call the checked-in Gradle wrapper, and a local IntelliJ-based IDE installation on platform `261` or newer. AI agents MUST include `AI=1` in every Make invocation to keep output concise while preserving errors and exit codes.

The Makefile defaults to `/Applications/PhpStorm.app` and its bundled Java runtime on macOS:

```bash
make help AI=1              # List available commands
make test AI=1              # Run headless unit tests
make build AI=1             # Run checks and create the unsigned plugin ZIP
make zip AI=1               # Create the unsigned ZIP without running tests
make check AI=1             # Run Gradle verification tasks
make verify-plugin AI=1     # Check binary compatibility against IDE_PATH
make sign-plugin AI=1       # Build and sign the ZIP without tests or verification
make verify-signature AI=1  # Build, sign, and verify the signature without tests
make release AI=1           # Run checks, tests, Verifier, signing, and signature verification
make clean AI=1             # Remove build output, including prepared release ZIPs
make run-ide AI=1           # Launch a sandbox IDE for manual checks
```

Upload an existing, manually verified release archive with:

```bash
make publish-plugin AI=1 PLUGIN_ZIP="/path/to/code-remarks-<version>-signed.zip"
```

Override `IDE_PATH` and `JAVA_HOME` through environment variables or Make arguments when needed:

```bash
make build AI=1 IDE_PATH=/path/to/IDE JAVA_HOME=/path/to/jdk
```

`PHPSTORM_PATH` remains a fallback alias. `IDE_PATH` accepts a macOS app bundle or an IDE installation directory; override `JAVA_HOME` for nonstandard runtime layouts. Other IDE products and newer platforms need runtime verification before claiming support.

Use Gradle directly only for tasks or options not exposed by the Makefile. AI agents MUST pass `--quiet --console=plain` in direct Gradle invocations. Successful commands in quiet mode may produce no output; use the exit code to determine success. The plugin ZIP is written to `build/distributions/`. Gradle downloads dependencies, but automatic IDE and JDK downloads are disabled. JVM bytecode targets Java 21.

`verify-plugin` runs Plugin Verifier in offline mode against the installed `IDE_PATH`; it does not download additional plugin dependencies. Review unresolved dependencies in the reports under `build/reports/pluginVerifier/`. CI pins the verification IDE to PhpStorm 2026.1. A successful check covers that IDE build only and does not establish compatibility with every product or future platform version. Do not weaken verification failure levels or suppress API problems just to make checks pass.

## Release and Publishing Workflow

Use the `code-remarks-release` skill whenever the user requests a release. Prepare release changes through a branch based on `develop` and a PR into `develop`. Promote all changes from `develop` into `main` through a release PR; this is the only PR allowed to target `main`. Build and publish releases from the resulting `main` commit.

Before preparing a release, increase `version` in `build.gradle.kts` and update `<change-notes>` in `src/main/resources/META-INF/plugin.xml` in English. Marketplace does not accept a second upload with the same version.

Use this sequence: merge release preparation into `develop` → merge the release PR from `develop` into `main` → check out the resulting `main` commit → `make release AI=1` → manually install and verify the signed ZIP → create a GitHub release targeting that exact `main` commit with that ZIP attached → `make publish-plugin AI=1 PLUGIN_ZIP="..."`. The signed archive is `build/distributions/code-remarks-<version>-signed.zip`. Preserve the exact reviewed archive for both GitHub and Marketplace; do not rebuild or sign it again between those steps. Copy it outside `build/` before running `make clean AI=1` if it is still needed.

`publish-plugin` requires an explicit `PLUGIN_ZIP`, accepts relative or absolute paths, and uploads only that file. It does not build, test, run Plugin Verifier, or sign. The uploaded version and change notes come from the archive, not the current source tree. It uploads to the default Marketplace channel; public availability follows JetBrains approval. A request to prepare a release does not authorize creating a GitHub release or uploading to Marketplace.

Local signing credentials are stored in the ignored `.signing/` directory: `private.pem` and `chain.crt`. Signing commands prompt privately for the key password unless `PLUGIN_SIGNING_PASSWORD` is set. Override file paths with `PLUGIN_SIGNING_KEY_FILE` and `PLUGIN_SIGNING_CERTIFICATE_FILE` when needed. `publish-plugin` prompts privately for the Marketplace token unless `PUBLISH_TOKEN` is set and does not need the signing key or its password. Non-interactive commands require the corresponding secret environment variables. Never print secrets, commit them, put them in command-line arguments, or ask users to paste them into chat. Do not overwrite existing signing credentials during checks; use temporary test credentials and separate output paths when testing signing.

## Coding Style & Naming Conventions

Write idiomatic Kotlin using four-space indentation, `UpperCamelCase` classes, `lowerCamelCase` functions and properties, and package-aligned file placement. Follow established best practices and apply SOLID, DRY, KISS, and YAGNI pragmatically: keep responsibilities focused, avoid duplicated logic, and introduce abstractions or design patterns only when they solve a concrete problem. Keep testable logic separate from IDE and UI integration. No dedicated formatter or lint task is configured; match surrounding code.

## Language

Write code identifiers, comments, documentation, OpenSpec artifacts, test descriptions, and developer-facing messages in English. Translate existing non-English development text when modifying it.

All user-facing plugin strings MUST use translation resources; do not hardcode them in Kotlin or `plugin.xml`. This includes action labels, buttons, tooltips, dialogs, validation and error messages, notifications, accessibility text, and generated text such as export labels and the default introduction. Use `CodeRemarksBundle.message(...)` in Kotlin and the registered resource bundle for action declarations in `plugin.xml`. Add or update matching keys in `src/main/resources/messages/CodeRemarksBundle.properties` (English defaults) and `CodeRemarksBundle_ru.properties` (Russian translations). Use message parameters instead of concatenating translated sentence fragments. Follow the IDE UI language through `DynamicBundle`, with English as the fallback. Preserve user-authored text without translating it. Technical identifiers, resource paths, and other non-user-facing strings do not require translation.

## README Guidelines

Keep `README.md` a concise introduction for plugin users: what it does, how to install and use it, a representative output example, important limitations, and essential build commands.

- Change the README only when existing text becomes inaccurate or users need new instructions. A feature or bug fix does not automatically require a new paragraph or section.
- Prefer updating an existing sentence or example. Match the surrounding level of detail and keep the change as small as possible.
- Describe user-visible outcomes in plain language. Omit implementation details, normalization algorithms, whitespace rules, coordinate encodings, exclusive endpoints, serialization, legacy compatibility mechanics, and exhaustive edge cases unless the user explicitly requests them.
- Keep technical contracts, detailed behavior, design decisions, and verification records in OpenSpec artifacts or other appropriate developer documentation. Do not copy them into the README to document implementation completeness.
- Use one representative example instead of cataloging every supported variation. Mention a limitation only when it affects a user's practical choice or expectations.
- Before adding text, ask whether it helps someone install or use the plugin. If the existing wording remains accurate and sufficient, leave it unchanged. For example, prefer “Locations and snapshots are captured when you create a remark” over an explanation of how line and column boundaries are calculated.

## Testing Guidelines

Tests use JUnit 4, with `*Test.kt` filenames and descriptive backtick method names. Cover changed behavior, especially selection boundaries, diff line mapping, persistence compatibility, and export output. No coverage threshold is configured. Run `make test AI=1`; also run `make verify-plugin AI=1` when changing IDE integration or platform dependencies. Manually verify editor, Git Diff, and tool-window interactions in the sandbox IDE when affected. Plugin Verifier does not replace behavior tests or manual UI checks.

## Commit & Pull Request Guidelines

AI agents MUST obtain explicit user confirmation of the exact branch name before creating or renaming a branch, and of the complete commit message before each commit. A general request to commit or push does not count as confirmation of either. If an already confirmed name or message changes, obtain confirmation again.

All new non-merge commits MUST follow [Conventional Commits 1.0.0](https://www.conventionalcommits.org/en/v1.0.0/): `<type>[optional scope][!]: <description>`. Standard Git and GitHub merge messages are exempt from commit-message validation. Use English, concise imperative descriptions, and one coherent change per commit. Use `feat` for new features, `fix` for bug fixes, and appropriate types such as `docs`, `style`, `refactor`, `perf`, `test`, `build`, `ci`, or `chore` for other changes. Mark breaking changes with `!` before the colon or a `BREAKING CHANGE:` footer that explains the incompatibility.

Create every new work branch from the up-to-date `develop` branch. All ordinary PRs MUST target `develop`. The sole exception is the release promotion PR from the existing `develop` branch into `main`, handled by `code-remarks-release`.

Conventional Commits defines commit messages, not branch names. As a repository-specific extension, all new work branches MUST use `<type>/<short-description>`, with the same types as commits and an English lowercase kebab-case description, for example `feat/markdown-export`, `fix/diff-line-mapping`, or `docs/commit-conventions`.

PRs should explain the behavior change, link relevant issues or OpenSpec changes, and report test results. Include screenshots for UI changes and the diff view and selected side for diff-related fixes.

PR titles MUST also follow the commit message convention so they can be used as squash commit subjects. The `Conventions` GitHub Actions workflow validates the PR route, source branch name (except `develop` for a release PR into `main`), PR title, and every non-merge commit in each PR, including after title edits and new pushes. It does not validate existing history outside the PR or direct pushes to the default branch. When squash merging, retain the validated PR title as the commit subject. English language and imperative wording still require human review.

Both `develop` and `main` are protected in GitHub. All changes MUST go through a PR; direct pushes are prohibited, including for administrators. The `Validate branch, commits, and PR title` status check MUST pass, and the PR branch MUST be up to date with its target branch before merging. Force pushes to and deletion of either branch are prohibited. Approval from another reviewer is not required. Preserve shared ancestry by using a merge commit rather than squash or rebase merging the release PR. Before the next promotion, bring the previous release merge commit from `main` into `develop` through a work branch and a PR into `develop`. If `main` has diverged, resolve it through a work branch based on `develop` and a PR into `develop` before promotion.

## Configuration & Specifications

Never commit `.idea/workspace.xml`: it contains personal remarks and code snapshots. Keep OpenSpec configuration and artifacts consistent with the English-language requirement above, retaining structural headings and SHALL/MUST keywords.

Keep `.signing/` and `/marketplace/` excluded from Git. The `marketplace/` directory contains local listing artwork and screenshots; these are uploaded separately in Marketplace and are not packaged in the plugin ZIP.
