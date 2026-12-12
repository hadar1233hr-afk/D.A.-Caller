# Independent sherpa-onnx2.0.3 engine archive inspection

The public engine AAR was downloaded once from the publisher's GitHub release;
no ELCH APK, speech/AI weights or NEX repository was accessed. Its actual
52,411,426 bytes match the published SHA256
`4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50`.
ZIP CRC and all26 entry paths were checked. Inventory, actual compiled API and
ARM64/x86_64 ELF results are retained here; the AAR/native binaries are not
committed or packaged in DA CALLER. Manifest minSDK21 has no permissions.
Each of four ABIs contains ORT, C, C++ and JNI libraries; no separate model-weight
entry or assets exists. Inspected 64-bit ELF load alignments are16KiB, which
does not establish successful loading on a16KiB Android device.

Pinned source reference:
`k2-fsa/sherpa-onnx@38016c6e0622e90bf417c35e8b47e0eb805af417`.
The source is Apache2; its Android ORT reference is1.28.2. The AAR has no license
or notice files. Exact bundled/static dependency notices and binary provenance
remain to verify before redistribution. TTS API presence does not establish
eSpeak GPL linkage: [v2.0.0 removed eSpeak/Piper](https://github.com/k2-fsa/sherpa-onnx/pull/4055),
corroborated by pinned source and warnings in the actual JNI. This observation
is not a complete SBOM/license closure.

Actual classes reference Kotlin runtime types without including the stdlib;
flat AAR integration therefore also needs an explicit compatible pinned Kotlin
dependency. Recognizer/stream wrappers load JNI statically, expose raw native
pointers, lack closed/synchronized safeguards and have no inspected native
cancel API. Serialize ownership and calls; stop mic/feed and invalidate stale
results on cancellation, wait for native work, then release streams before the
recognizer. Thread interruption is not native cancellation. Java catches can
handle linkage/initialization failures, not contain a native crash. A separately
tested process boundary is needed for a dialer-crash-containment claim.

Require complete authenticated encoder/decoder/joiner/tokens identity, exact
bytes/hashes, license/attribution, real format/configuration checks and immutable
reader lifetime before loading. Zipformer token hash and exact preferred ELCH
release identity/license remain unresolved; the catalog stays disabled. No
engine was compiled/loaded into DA CALLER, no Hebrew inference was executed,
and no ARM64/8GB accuracy, latency, RAM or battery result is established. Both
models remain optional external files; the dialer remains independent.

## 4 December primary-source supplement

[Exact Eigen source and ORT publisher-byte audit](dec04-primary-source-audit/README.md)
now verifies the pinned Eigen5.0.1 archive/licenses and all four bundled ORT
library hashes against the actual publisher ZIP. Per-file license obligations,
absent active MPL-only guard, missing ORT notices and source/runtime limits are
explicit. This is research only; complete redistribution/inference proof remains
open. Earlier observations above retain their original3December scope.
