# Exact Eigen source and ONNX Runtime publisher bytes — 4 December2026

This supplements the earlier source/notice audit during the existing Maven
backoff. It contains research receipts and selected unmodified source/license
samples only. No engine, dependency, permission, APK, model catalog or weight
was added to DA CALLER. No upstream source/native binary was executed, and no
Maven request or CI retry was made.

## Eigen5.0.1 primary source

The actual [official source archive](https://gitlab.com/libeigen/eigen/-/archive/5.0.1/eigen-5.0.1.tar.gz)
is 2,967,272 bytes/SHA256
`e9c326dc8c05cd1e044c71f30f1b2e34a6161a3b6ecf445d56b53ff1669e3dec`.
It exactly matches BOTH previously inspected consumer pins: kaldi-native-fbank
v1.23.1 and kaldi-hmm-gmm v1.2.1. Their original CMake file bytes independently
match their returned Git blob identities; receipts include both references.
Archive path/bounds checks passed before retaining only regular selected members.

Primary `COPYING.README` says Eigen is primarily MPL2 with additional
MPL2-compatible notices. Exact licenses and representative source are retained
verbatim in `exact-eigen-notices-and-source-samples.zip`, with per-member hashes:

| Source member or group | Actual finding |
| --- | --- |
| `Eigen/Core` | Includes `Half.h` and `BFloat16.h` unconditionally |
| `Half.h` | MPL2 plus Fabian Giesen's permissive conversion-routine notice |
| `BFloat16.h` | TensorFlow Authors' Apache2 notice |
| MKL/BLAS/LAPACKE/Pardiso adapters | Intel BSD3 notices |
| `AlignedBox.h` | Separate Willow Garage/OSRF BSD3 transform notice |
| Unsupported LevenbergMarquardt | MINPACK notice/acknowledgment conditions |
| `bench/btl/` | Actual GPL2-or-later benchmark sources, not a finding of AAR linkage |

Top-level `COPYING.BSD` covers Intel2011 and does not replace every per-file
attribution. MPL2 source/executable distribution conditions include supplying
covered source and retrieval information (§3.2); §3.3 permits other files in a
larger work to retain their own terms. Retain applicable Apache/BSD/MINPACK and
per-file notices for actual contributing code before any future packaging.
The selected source remains under its original per-file licenses; it is not
relicensed by DA CALLER's repository license.

All regular archive files were statically scanned: no SPDX identifier markers;
legacy license comments remain substantive. `EIGEN_MPL2_ONLY` occurs only once,
in historical `CHANGELOG.md`, and has NO active compile guard in this exact
archive. Defining it cannot establish exclusion of non-MPL portions here.
`IncompleteLUT.h` explicitly records permission for MPL2 relicensing despite
historical GNU text. FFT documentation's optional external GPL FFTW backend is
not evidence of GPL linkage in the inspected AAR. The source defaults the BTL
benchmark option OFF; both consumer recipes disable testing/docs. Those settings
show intent, not an actual prebuilt binary's compilation/link trace.

This closes the exact Eigen archive/primary-notice availability gap. Which
headers, modifications, compile definitions and backends contributed to the
prebuilt AAR remains unverified; full redistribution closure is still open.

## Exact ONNX Runtime publisher ZIP and AAR comparison

The actual [publisher ZIP](https://github.com/csukuangfj/onnxruntime-libs/releases/download/v1.28.2/onnxruntime-android-1.28.2.zip)
is 33,765,715 bytes/SHA256
`01518867f78241138b6aa25925802e843a4fa9085af8d303d49e35bbb52aff4d`,
matching its published digest and the inspected sherpa dependency reference.
All 36 entries passed size/path/CRC checks. It has no LICENSE/NOTICE/COPYING entry
and no standalone ONNX/GGUF/TFLite model entry. No engine library, AAR or publisher
ZIP is retained in this repository evidence. Actual native bytes match the inspected
sherpa2.0.3 AAR (`4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50`)
for **all four ABIs**:

| ABI | Actual bytes | Identical publisher/AAR SHA256 |
| --- | ---: | --- |
| arm64-v8a | 22249560 | `33847ad43bffe204699fd4a27f7f3603452a8cdaf2f9a44983a0bc31ffcf2da1` |
| x86_64 | 25581120 | `087e84297cad64acb823c3d901d6e0cc934e91add7cdb20da802cd1c0bea5c3e` |
| armeabi-v7a | 15359592 | `7a8f17a707e52e0ac3a026be319272876d9eae61f4bb19585292772d785f7744` |
| x86 | 26491148 | `fcb6cd80415f7951e58fdd8158a238946dce3710d5fee492b67174d5131f9eee` |

This establishes identity between publisher and bundled libraries, beyond an embedded
version string. It is NOT reproducible source-build proof. Primary bundled
headers carry Microsoft copyright/MIT declarations; their exact hash/notice
excerpts are retained. The exported header declares `ORT_API_VERSION 26`;
C API numbering is not the same claim as the ZIP/native release label1.28.2.
Do not infer a Maven skeleton fallback, compatibility defect or successful
runtime negotiation from those numbers alone. Future loading must actually
negotiate supported API and fail closed if unavailable.

An exact Microsoft `v1.28.2` Git reference lookup returned404 through the
available GitHub read interface. No nearby version/license was substituted;
the reason for reference unavailability is not established. The inspected
publisher workflow's possible Maven AAR-skeleton fallback remains a source
mechanism, not a measured choice for this release. Native/source provenance,
complete bundled third-party notices and redistribution readiness remain open.

## Limits and continuation

The separate four-SDK cache was actually verified on CI with 0 GET attempts; the remaining
compile-classpath429 and trusted-PR Gradle metadata-cache candidate remain as
recorded in `dec04-gradle-cache-persistence`. Current app tree remains
`c7d36f81a3d24c8211a99ab033ad48d33782c139`. Identical-app local 546 host/177 tooling/
build/lint proof is retained, not rerun for this research-only change.
Remote PR8 stays4ad2d0c; save this research as the next unadvanced checkpoint
after941ba98. Do not move the branch/requestCI/Maven before the selected
**2026-12-04T03:21:22Z** backoff. Afterward recheck HEAD/noactive and advance
directly to the latest saved checkpoint for one CI, not multiple intermediate
pushes. No schedule, PR7, other-product, signing-pin, key or secret change.

Actual new44main/restarted-denied/restoration/nine-gates/model18/upgrade/full
visual proof is still required for the call-bar candidate. Exact ELCH identity/
license/model files, real external import/download/engine load/Hebrew inference,
8GB/device measurements and owner-independent backup remain open. No model or
inference capability, final signing/upgrade approval, new APK delivery or official
publication is claimed. No task/usage/network restriction was bypassed.
