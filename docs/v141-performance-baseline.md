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


## Manual Stage 6 build audit

Run **Stage 6 performance audit** from GitHub Actions with the desired ref.
The workflow compares unsigned clean release builds against the v1.4.0 tag,
checks the selected dependency graphs, and tests Configuration Cache and a
private temporary local build cache. It uploads the measurement and checkout
metadata for 14 days. The normal CI does not run this audit or reuse its
artifacts. Neither workflow enables the build cache for normal or signed builds.

Normal CI continues to run tests, Lint, signed QA builds, signature continuity
checks, APK-size comparisons and R8 mapping uploads. CodeQL and dependency
auditing remain separate required checks. Device measurements still require
the ADB procedure above.

The manual workflow requires only read access to repository contents. It uses
no signing secrets. GitHub requires the workflow to exist on the default
branch before it can be manually dispatched.
