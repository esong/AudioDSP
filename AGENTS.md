# WSL Commands

Use these commands from the repository root (`AudioPipeline/`) when building or testing under WSL.

## Environment setup

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_SDK_ROOT=$ANDROID_HOME
export PATH="$ANDROID_HOME/cmake/3.22.1/bin:$PATH"
```

`local.properties` currently points at a Windows SDK path. That is fine for Android Studio on Windows, but WSL runs should always override it with the Linux SDK path above.

## Persistent Repo Notes

- In WSL, always use the Linux SDK and NDK at `$HOME/Android/Sdk`. Do not use the Windows SDK path from `local.properties` for native builds.
- `./gradlew testDebugUnitTest` is a fast JVM-only verification path. `./gradlew build` also exercises `audiodsp` CMake and NDK tasks.
- A good native sanity check before a full build is `./gradlew :audiodsp:configureCMakeDebug[arm64-v8a]`.
- If native build logs mention `windows-x86_64`, the wrong SDK/NDK path is being used in WSL.
- DSP delivery commands are documented in `docs/build-matrix.md`. Keep `audiodsp` deliverable verification centered on module-local tasks.

## OpenCode

`opencode` is available in this environment as an agent harness. Use it from the repository root.

Open the interactive TUI for this repo:

```bash
opencode .
```

Run a one-off non-interactive task against this repo:

```bash
opencode run "review the unstaged diff" --dir "$PWD"
```

Useful discovery commands:

```bash
opencode --help
opencode run --help
opencode agent --help
opencode agent list
```

Notes:

- `opencode .` is the right command when the goal is to open the repo in the harness.
- `opencode run ... --dir ...` is the right command when the goal is to ask the harness to review, explain, or change code from bash.
- `opencode` is not VS Code; use `code .` only when the user explicitly wants the editor, not the agent harness.

## Compile

```bash
./gradlew :audiodsp:assembleDebug
./gradlew :audiodsp:assembleRelease
```

For a broader repo-level compile check:

```bash
./gradlew build
```

## Delivery

```bash
./gradlew :audiodsp:exportDeliveryAars
```

## Unit tests

```bash
./gradlew testDebugUnitTest
```

Module-specific test commands:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :audiodsp:testDebugUnitTest
```

## Instrumentation tests

These are not part of the DSP delivery path. Use them only when device-level verification is explicitly needed:

```bash
./gradlew :app:connectedDebugAndroidTest
```
