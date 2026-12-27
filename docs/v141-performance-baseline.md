# v1.4.1 performance baseline

Baseline source: 5075dbdba61113d4a94b41906b32f65a1ab80080 (v1.4.0).
Published APK: 1727530 bytes; SHA-256 fd9821260604c679632d6a90e43f03a17967f2c47b1414bb51ec8b5f56af194d (release metadata, not independently downloaded).

## Opt-in JVM benchmark

```sh
HISSI_BENCHMARK=1 gradle --no-daemon :app:testDebugUnitTest --tests '*OptimizationBenchmarkTest' --rerun-tasks
```

Read HISSI_BENCHMARK rows in app/build/test-results/testDebugUnitTest/TEST-*.xml.
Five warmups, fifteen samples, median and nearest-rank p95 in ns. Setup excluded; correctness assertions included. Compare on the same JDK, hardware and build configuration. Synthetic data only. Ordinary CI executes one correctness pass without timing; opt-in enables repeated timing. Run baseline before modifying production code; record raw output, commit, environment and repeat after changes.

## APK breakdown

```sh
apkanalyzer apk file-size app-release.apk
apkanalyzer dex list app-release.apk
apkanalyzer files list app-release.apk
```

Record compressed APK size, DEX and resources, certificate and SHA-256. Compare signed release builds with identical settings.

## Remaining measurements

Device startup, frame timing, peak memory, SQLite, HTML and backup benchmarks require further fixtures or Android device access. Record device/API, refresh rate, thermal state and repeated samples; do not claim device results from JVM timings. Preserve Android 8+, Material UI, existing data formats and security. No release without approval.

## Device measurement procedure (ADB)

Use the same signed build type, device, Android version and thermal conditions for both revisions. Resolve the launcher component with `adb shell cmd package resolve-activity --brief com.chikuwadon.hissidroidplus`. Repeat cold starts using `adb shell am start -W -S -n COMPONENT` and record TotalTime and WaitTime; record warm starts separately without -S. Reset frame counters with `adb shell dumpsys gfxinfo com.chikuwadon.hissidroidplus reset`, exercise identical navigation, scrolling and analysis interactions, then collect `adb shell dumpsys gfxinfo com.chikuwadon.hissidroidplus framestats`. Collect `adb shell dumpsys meminfo com.chikuwadon.hissidroidplus` at identical checkpoints; these are snapshots, not peak measurements. Use Perfetto for peak and frame investigation. Record at least 15 startup samples and median/p95. Do not mix cold and warm results.

Baseline Profiles: defer adding a profile or benchmark dependency until device traces identify startup hot paths and a signed release A/B comparison demonstrates a worthwhile improvement relative to APK size. The existing profileinstaller constraint alone does not establish profile installation. Keep R8 and resource shrinking enabled; preserve Fragment/ViewModel restoration and the HomeActivity preferences namespace.

Archive sorting: retain Kotlin ordering for post-count sorts because SQLite binary text ordering is not identical to Kotlin UTF-16 ordering for all URLs. SQL date filtering and viewed-time ordering remain enabled.

## Stage 6 audit reuse

On an authorized maintainer PR, normal tests, lint, debug and signed release
builds, signature verification and the current APK-size comparison still run.
When build configuration differs from the PR base, the CI may reuse a Stage 6
measurement from a successful run of the same PR. The configuration digest
covers tracked build inputs, tools and workflows, excluding application Kotlin
and Java sources and documentation. The runner image, JDK, Gradle and Android
SDK identities and the v1.4.0 baseline commit must also match. Missing identity,
provenance, artifacts or digest, and any mismatch, causes a fresh audit.

The artifact records the original measured checkout and run. Its timings and
isolated cache experiment apply to that checkout. They do not measure changed
application source. Measurements expire after seven days. The normal build
cache remains disabled, and signed builds continue to disable both caches.
The artifact is downloaded only from a successful maintainer run of this
workflow on the same repository and PR, with its GitHub SHA-256 checked.

Run the regression tests with `python3 -m unittest discover -s tools/tests -v`.
