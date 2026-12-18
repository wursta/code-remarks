# Code Remarks

[![Build](https://github.com/wursta/code-remarks/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/wursta/code-remarks/actions/workflows/build.yml?query=branch%3Amain)
[![JetBrains Marketplace version](https://img.shields.io/jetbrains/plugin/v/37381?label=Marketplace)](https://plugins.jetbrains.com/plugin/37381-code-remarks)
[![IntelliJ Platform 2026.1+](https://img.shields.io/badge/IntelliJ%20Platform-2026.1%2B-blue)](#installation)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue)](LICENSE)

Personal code review notes in **IntelliJ-based IDEs**. Leave comments in the editor or Git Diff, then copy all active remarks with their code snippets into a single message for your AI coding agent.

## Features

- Add remarks to a line or selected block in the editor and Git Diff.
- Keep a snapshot of the code as it was when you created the remark.
- Organize active and resolved remarks with search and file grouping.
- Navigate to code, edit remarks, and mark them as resolved.
- Copy all active remarks with file paths, line numbers, and optional code snippets. Customize the message introduction in settings.

The plugin stores remarks locally. It does not send them over the network or modify your source code.

## Installation

The plugin targets **IntelliJ Platform 261 (2026.1) or newer** and requires the platform and VCS modules. One ZIP is used across products. Builds can use a local PhpStorm, IntelliJ IDEA, WebStorm, or another compatible IntelliJ-based IDE. Runtime compatibility has currently been checked only in PhpStorm 2026.1; other products and newer platforms require verification. The plugin descriptor has no upper build bound; this allows installation on newer platforms without guaranteeing runtime compatibility.

1. [Build the plugin ZIP](#build) from source.
2. In your IDE, open **Settings → Plugins → ⚙ → Install Plugin from Disk…**.
3. Select the ZIP from `build/distributions/`.
4. Restart the IDE. A restart is also required after updates.

To update, build a new ZIP and repeat these steps. To disable or uninstall the plugin, open **Settings → Plugins**.

## Quick start

UI labels below use English. The plugin follows the IDE language, with English and Russian translations.

1. Select code in the editor or Git Diff. Without a selection, the plugin uses the line at the caret.
2. Open the context menu and choose **Add remark…**. This action is also available on the selection toolbar.
3. Enter your comment and click **Save**, or press `Cmd+Enter` / `Ctrl+Enter`.
4. Open the **Code Remarks** tool window on the right. Add any remaining remarks, then click **Copy**.
5. Paste the message into your agent chat. Once a fix is ready, mark the remark as resolved.

Copy includes all active remarks, even those hidden by search. Resolved remarks stay in a separate tab.

## Keyboard shortcuts

In **Settings → Keymap**, search for **Copy all active remarks**, then right-click it and choose **Add Keyboard Shortcut**. No shortcut is assigned by default. The action copies saved active remarks from the current project, including when the Code Remarks tool window is closed or has not been opened.

You can also assign a shortcut to the existing **Add remark…** action.

## Example output

Each copied remark includes a saved location, your comment, and, by default, a code snapshot. Disable **Include code snippets when copying** in **Settings → Tools → Code Remarks** to omit code from both single and bulk copying. Saved snapshots remain available locally, including through **Copy saved code**. The plugin adds an introduction before the list; you can change or remove it in settings.

````text
1. src/Service/OrderService.php#L42-L48
   Fetch the data in a single query before the loop.

   ```php
   foreach ($orders as $order) {
       load($order);
   }
   ```
````

## Storage and limitations

Each project has its own remarks. The IDE stores them in `.idea/workspace.xml`. Keep this file out of Git: it contains your comments and code snapshots. Deleting the file deletes your remarks. The plugin does not provide backups.

Locations and snapshots are captured when you create a remark. They do not track later edits or file renames. If the saved location is unavailable or refers to an older version of the code, the plugin opens the saved snippet. The merge conflict resolution viewer is not supported.

## Build

You need Make and a local IntelliJ-based IDE on platform 261 or newer. The Makefile defaults to `/Applications/PhpStorm.app` and its bundled Java runtime on macOS.

```bash
make help      # List available commands; also shown by plain make
make test      # Run headless unit tests
make build     # Run checks and build the plugin ZIP
make zip       # Build the plugin ZIP without running tests
make run-ide   # Launch the sandbox IDE
make check     # Run Gradle verification tasks
make verify-plugin # Check binary compatibility against the installed IDE
make clean     # Remove build output
```

Add `AI=1` to any Gradle-backed Make command for concise, plain-text output:

```bash
make build AI=1
make test AI=1
```

This suppresses command echo and Gradle progress output while preserving errors and exit codes. Successful commands may produce no output. Output from launched applications, including the sandbox IDE, may still appear. `make help AI=1` keeps the full command reference.

Select an IDE and optionally override its bundled Java runtime through environment variables or Make arguments:

```bash
make build IDE_PATH="/Applications/IntelliJ IDEA.app"
make build IDE_PATH=/path/to/ide JAVA_HOME=/path/to/jdk
```

`IDE_PATH` accepts a macOS `.app` bundle or an IDE installation directory. Make uses `Contents/jbr/Contents/Home` for app bundles and `jbr` for installation directories; set `JAVA_HOME` if your installation uses a different layout. `PHPSTORM_PATH` remains a fallback alias.

You can also call the Gradle wrapper directly:

```bash
JAVA_HOME=/Applications/PhpStorm.app/Contents/jbr/Contents/Home \
  ./gradlew -PidePath=/Applications/PhpStorm.app test buildPlugin
```

Path precedence for direct Gradle calls is `-PidePath`, `IDE_PATH`, `-PphpStormPath`, then `PHPSTORM_PATH`. Make exports its selected `IDE_PATH` using the generic option, the legacy alias, or the default in that order.

Gradle downloads dependencies on the first run. It does not download additional IDEs or JDKs.

The plugin ZIP is written to `build/distributions/`.

## Signing a release

Local signing credentials live in `.signing/`, which is excluded from Git. Generate an encrypted RSA key and a self-signed certificate once, using your own password in OpenSSL's terminal prompts:

```bash
umask 077
mkdir -p .signing
chmod 700 .signing
test ! -e .signing/private.pem && openssl genrsa -traditional -aes256 -out .signing/private.pem 4096
test ! -e .signing/chain.crt && openssl req -new -x509 -sha256 -days 365 -key .signing/private.pem -out .signing/chain.crt -subj '/CN=wursta/emailAddress=wursta@gmail.com'
```

Do not overwrite an existing key. Back up the key and certificate separately, store the password in a password manager, and renew the certificate before it expires.

Build a release with checks, signing, and signature verification in one command. Make prompts for the key password without displaying it or recording it in shell history:

```bash
make release AI=1
```

`release` runs build checks and tests, offline Plugin Verifier against `IDE_PATH`, signing, and signature verification. The result is `build/distributions/code-remarks-<version>-signed.zip`. Use `make sign-plugin AI=1` to build and sign without checks or signature verification. The existing `make verify-signature AI=1` command builds, signs, and verifies without running build checks. All signing commands also accept an existing `PLUGIN_SIGNING_PASSWORD` environment variable, which is required for non-interactive use. Regular builds and CI do not require signing credentials. To use credentials stored elsewhere, set `PLUGIN_SIGNING_KEY_FILE` and `PLUGIN_SIGNING_CERTIFICATE_FILE` to their paths. Never commit signing credentials or passwords.

## Publishing an update

Prepare and publish an update in separate steps:

Create all work branches from up-to-date `develop` and target `develop` in ordinary PRs. Both `develop` and `main` require PRs. Use the `code-remarks-release` skill for release requests.

1. Increase `version` in `build.gradle.kts` and update `<change-notes>` in `src/main/resources/META-INF/plugin.xml`; merge preparation into `develop` through a PR.
2. Merge all changes from `develop` into `main` through a release PR using a merge commit. This is the only PR allowed to target `main`.
3. Check out the resulting `main` commit and run `make release AI=1` to build, check, and sign the release.
4. Install the signed ZIP in your IDE and manually verify the plugin.
5. Create a GitHub release targeting that exact `main` commit with the same signed ZIP attached.
6. Upload the reviewed ZIP to JetBrains Marketplace:

```bash
make publish-plugin AI=1 PLUGIN_ZIP="build/distributions/code-remarks-<version>-signed.zip"
```

`PLUGIN_ZIP` is required and accepts a relative or absolute path, including a downloaded GitHub release asset. Quote paths containing spaces. Publishing uploads exactly that file, without rebuilding, running tests, or signing it again. The version and change notes come from the supplied ZIP; Marketplace does not accept another upload with the same version. Keep the reviewed archive unchanged between manual verification, GitHub release, and Marketplace upload.

Generate a personal access token in your [Marketplace profile's My Tokens section](https://plugins.jetbrains.com/author/me/tokens). Use the account that can publish updates to Code Remarks. Make prompts for the Marketplace token without displaying it or recording it in shell history, then passes it to Gradle through the command's environment. Publishing does not require the private signing key or its password.

If `PUBLISH_TOKEN` is already set in the environment, Make skips the prompt. It is required for non-interactive publishing. Never commit the token or put it in command-line arguments.

The ZIP is uploaded to the default Marketplace channel. A successful upload submits the update for Marketplace review; it does not bypass approval. Ordinary builds and CI do not publish or require a Marketplace token.

## Continuous integration

Deferred compatibility and API warnings, their rationale, and review triggers are tracked in [Known warnings](KNOWN_WARNINGS.md).

GitHub Actions runs checks, unit tests, and plugin ZIP packaging on pushes and pull requests. The workflow can also be started manually from the Actions tab. New commits cancel older runs for the same event and ref.

CI builds its Docker environment on the GitHub runner using `.docker/ci/Dockerfile`: Ubuntu 24.04, PhpStorm 2026.1 verified against its official SHA-256 checksum, and the IDE's bundled Java runtime. It runs `make build AI=1` followed by `make verify-plugin AI=1` inside the container. Plugin Verifier checks the ZIP against the installed PhpStorm 2026.1; local runs use `IDE_PATH`, without downloading another IDE or JDK. Plugin Verifier runs in offline mode and does not download additional plugin dependencies; unresolved dependencies must be reviewed in its reports. The verifier tool itself is resolved by Gradle. Compatibility problems and the Gradle plugin’s default API misuse failure levels fail the build. Docker layers and Gradle dependencies are cached between runs. Updating the IDE requires updating both the archive URL and checksum in the Dockerfile.

Successful runs provide a `code-remarks-plugin` artifact containing the installable ZIP. The `test-reports` artifact contains JUnit XML and HTML reports when available, including after test failures. The `plugin-verifier-reports` artifact contains compatibility reports when available, including after verification failures. Artifacts are retained for 3 days. CI compilation and unit tests do not replace manual editor, Git Diff, and tool-window checks.

Docker is used only by CI. Local development continues to use the installed PhpStorm and the Make commands above; no local Docker image download is required.

## Feedback

Report bugs or suggest improvements in [GitHub Issues](https://github.com/wursta/code-remarks/issues). For bugs, include your IDE product, IDE version, and plugin version, steps to reproduce, and the expected and actual behavior. For diff-related bugs, also specify the diff view and the selected side.

Author: [wursta](https://github.com/wursta).
