# WSL Commands

Use these commands from `/mnt/c/Users/007/AndroidStudioProjects/AudioPipeline` when building or testing under WSL.

## Environment setup

```bash
export ANDROID_HOME=/home/es/Android/Sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
export PATH="$ANDROID_HOME/cmake/3.22.1/bin:$PATH"
```

`local.properties` currently points at a Windows SDK path. That is fine for Android Studio on Windows, but WSL runs should always override it with the Linux SDK path above.

## Persistent Repo Notes

- In WSL, always use the Linux SDK and NDK at `/home/es/Android/Sdk`. Do not use `/mnt/c/Users/007/AppData/Local/Android/Sdk` for native builds.
- `./gradlew testDebugUnitTest` is a fast JVM-only verification path. `./gradlew build` also exercises `audiodsp` CMake and NDK tasks.
- A good native sanity check before a full build is `./gradlew :audiodsp:configureCMakeDebug[arm64-v8a]`.
- If native build logs mention `windows-x86_64`, the wrong SDK/NDK path is being used in WSL.

## Compile

```bash
./gradlew build
```

For a faster library-only native compile check:

```bash
./gradlew :audiodsp:assembleDebug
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

These require an emulator or connected device:

```bash
./gradlew connectedDebugAndroidTest
./gradlew :app:connectedDebugAndroidTest
./gradlew :audiodsp:connectedDebugAndroidTest
```
