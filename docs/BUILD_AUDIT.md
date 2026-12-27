# Build Performance & Cache Audit

Manual-only, unsigned build audit. Select performance (default), cache, or full. Performance compares a published stable tag with the selected development revision, with 1–5 repetitions (default 3), alternating order. Clean means app outputs cleaned, dependencies warmed. Unchanged and synthetic Kotlin input-change builds are measured separately. Medians and ranges are reported; timings are not release gates.

Cache mode validates the resolved Kotlin dependencies, strict configuration-cache reuse and input invalidation, and isolated local build-cache restore against uncached APK contents, including a changed packaged asset. Zero cache hits are inconclusive. APK byte hashes and ZIP content comparisons are separate. No signing keys, remote cache or shared Actions cache. Partial reports are uploaded when available. Normal CI remains independent.

The workflow must exist on the default branch before GitHub permits manual dispatch. Do not merge or publish solely to run this audit.
