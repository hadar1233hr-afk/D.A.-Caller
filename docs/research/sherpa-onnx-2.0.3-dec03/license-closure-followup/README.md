# Exact source/notice collection; redistribution closure remains open

The archive retains34 actual public source/notice documents retrieved through
GitHub's supported read interface. Every file was independently checked against
its returned Git blob identity; byte hashes and exact source refs are retained.
This contains no AAR, ELF, APK, model weights or key. DA CALLER dependencies,
permissions and engines were not changed.

The pinned sherpa source references kaldi-native-fbank1.23.1, utf8proc2.12.0,
kaldi-decoder0.4.0, kaldi-hmm-gmm1.2.1, simple-sentencepiece0.7,
kaldi_native_io1.23.2, kissfft febd4cae, OpenFst1.8.5-2026-07-09,
kaldifst1.9.0, json3.12.0 and conditional hclust-cpp2026-02-25. Their primary
licenses/notices were collected. This list is a source dependency inventory,
not a complete authenticated SBOM of the already-inspected binary.

Two transitive Eigen references specify5.0.1 and source SHA256
e9c326dc8c05cd1e044c71f30f1b2e34a6161a3b6ecf445d56b53ff1669e3dec.
The actual included headers and their redistribution terms still need review.
utf8proc's primary license contains both MIT notices and a distinct Unicode-data
notice with attribution/change conditions; do not reduce it to a single label.
Relevant Apache NOTICE/copyright and other transitive notices remain to collect.

The ORT publisher's1.28.2 release and Android asset digest match sherpa's pinned
reference. Its tag resolves to5cc3d2e84d9eade2562cf29a93fa3a520a75ca57. The
workflow builds native libraries from a Microsoft version ref and overlays them
onto a Maven AAR skeleton, which can fall back to1.26.0. That source mechanism
does not prove whether this particular published release used the fallback.
Both inspected ARM64/x86_64 binary libraries contain a standalone1.28.2 version
string; this is static evidence, not execution or complete source provenance.
The attempted exact Microsoft1.28.2 LICENSE path was unavailable; no nearby
version's license was substituted as proof of this binary's source.

The ordinary sherpa Android workflow uses a floating NDK. A distinct F-Droid
workflow pins27.2.12479018/C API OFF; the actual public AAR previously audited has
C API libraries and must not be called that separate reproducible artifact.
Complete binary provenance/license closure, the exact ELCH/model/tokens license
and identity, real engine loading/Hebrew inference and8GB measurements remain
pending. No model catalog or import/download/inference capability was enabled.
