# Build Matrix

This matrix is for the DSP library deliverable only. All required release checks run directly from `:audiodsp`.

## Environment

Run Gradle commands in WSL from the repository root with the Linux Android SDK:

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export ANDROID_SDK_ROOT=$ANDROID_HOME
export PATH="$ANDROID_HOME/cmake/3.22.1/bin:$PATH"
```

If native logs mention `windows-x86_64`, the wrong SDK or NDK path is being used.

## Required

| Category | Command | Why it exists | Expected result |
| --- | --- | --- | --- |
| Native sanity | `./gradlew :audiodsp:configureCMakeDebug[arm64-v8a]` | Fast proof that CMake and NDK configuration works in WSL | CMake configure succeeds for the DSP native build |
| DSP debug compile | `./gradlew :audiodsp:assembleDebug` | Confirms the debug Android library build works directly from the module | Debug AAR is produced |
| DSP release compile | `./gradlew :audiodsp:assembleRelease` | Confirms the release Android library build works directly from the module | Release AAR is produced |
| Delivery export | `./gradlew :audiodsp:exportDeliveryAars` | Produces the final comparison deliverables from the DSP module | Debug-unstripped AAR, release-stripped AAR, and `size-report.txt` are written under `audiodsp/build/outputs/aar-comparison/` |

## Wanted

| Category | Command | Why it helps | Expected result |
| --- | --- | --- | --- |
| DSP JVM tests | `./gradlew :audiodsp:testDebugUnitTest` | Fast regression coverage for Kotlin and JVM-side library logic | Unit tests pass |
| Full DSP build | `./gradlew :audiodsp:build` | Broader module-level verification beyond assemble tasks | Full `audiodsp` build succeeds |
| Full repo build | `./gradlew build` | Broader project verification when needed | Whole repo build succeeds |

## Deliverables

| Artifact | Source | Notes |
| --- | --- | --- |
| Debug unstripped AAR | DSP debug variant plus unstripped JNI libs | Used to compare full-symbol delivery size |
| Release stripped AAR | DSP release variant | Used as the final stripped delivery candidate |
| Size report | DSP delivery export task | Compares final `.aar` file sizes in bytes |

## Not Primary

- Inspect raw JNI `.so` outputs in Gradle intermediates.
- Compare per-ABI native library sizes manually.
- Run app assembly as a separate integration check outside the DSP delivery matrix.
- Run connected Android tests for `audiodsp`.
