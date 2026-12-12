# Optional local model and Hebrew ASR assessment

Assessed on 2026-11-27 from official repositories, model cards and license files.
This is a research checkpoint. No weights were downloaded, no model ran, and no
Android/Jelly Star accuracy, speed, RAM, battery or audio capability was tested.
The current assistant remains deterministic text rules. Complete its dedicated
native and visual validation before integrating these experiments.

## Recommended first experiment

Use pinned whisper.cpp v1.9.6, commit
`96ec4d9823e9d0211944172da35f9f29134af990`, with multilingual
`ggml-base-q5_1.bin`. Its maintainer-hosted metadata lists 59.7 MB and SHA-256
`422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898`.
This is published metadata, not a locally verified download. Exact bytes remain
unknown: the web tool could read the file page but not raw-pointer/API metadata;
no policy bypass was attempted.
[Model metadata](https://huggingface.co/ggerganov/whisper.cpp/blob/main/ggml-base-q5_1.bin)

The upstream Android example recommends tiny/base models. Its unquantized
reference memory table gives base approximately 388 MB and small approximately
852 MB; these are upstream reference figures, not Jelly Star measurements or
Q5_1 peak memory promises.
[Android sample](https://github.com/ggml-org/whisper.cpp/blob/v1.9.6/examples/whisper.android/README.md),
[reference table](https://github.com/ggml-org/whisper.cpp/blob/v1.9.6/README.md#memory-usage)

Whisper's tokenizer explicitly lists Hebrew as `he`; select multilingual
weights, never the English-only `.en` variant.
[Tokenizer](https://github.com/openai/whisper/blob/main/whisper/tokenizer.py)
The actual Java JNI demo sets English and enables realtime transcript printing.
A DA CALLER bridge must instead set the chosen Hebrew transcription language,
keep translation off, disable transcript/progress logging, own cancellation and
return text only to the reviewable input.
[JNI source](https://github.com/ggml-org/whisper.cpp/blob/v1.9.6/examples/whisper.android.java/app/src/main/jni/whisper/jni.c)

Both runtime and upstream Whisper use MIT; preserve their copyright/license
notices with any shipped code or converted weights.
[Runtime license](https://github.com/ggml-org/whisper.cpp/blob/v1.9.6/LICENSE),
[Whisper license](https://github.com/openai/whisper/blob/main/LICENSE)

## Optional local text model

Start with official `Qwen/Qwen3-0.6B-GGUF` /
`Qwen3-0.6B-Q8_0.gguf`, not an unaudited third-party Q4 conversion. The official
tree currently lists this one weight artifact: rounded 639 MB, published SHA-256
`9465e63a22add5354d9bb4b99e90117043c7124007664907259bd16d043bb031`.
Exact bytes and the downloaded hash are unverified. The card documents
non-thinking mode; bound context/output for the calling use case rather than
copying its desktop long-context examples.
[Official tree](https://huggingface.co/Qwen/Qwen3-0.6B-GGUF/tree/main),
[artifact metadata](https://huggingface.co/Qwen/Qwen3-0.6B-GGUF/blob/main/Qwen3-0.6B-Q8_0.gguf),
[card](https://huggingface.co/Qwen/Qwen3-0.6B-GGUF)

Qwen's family language table includes Hebrew. That does not establish this
small quantized model's command accuracy.
[Language table](https://qwenlm.github.io/blog/qwen3/)
The artifact's Apache-2.0 license requires preserving the license and applicable
notices, with modification notices if changed. No owner's acceptance was
performed for another gated model.
[Artifact license](https://huggingface.co/Qwen/Qwen3-0.6B-GGUF/blob/main/LICENSE)

Pinned llama.cpp v1.1.0, commit
`074f1f3f730c1d17f34645d62c1859c74bedbdd8`, is a candidate MIT runtime.
Its Android documentation describes GGUF URI/private-file loading and
NDK arm64 cross-compilation. This supplies a plausible implementation path;
DA CALLER has not compiled or executed it.
[Release](https://github.com/ggml-org/llama.cpp/releases/tag/v1.1.0),
[Android guide](https://github.com/ggml-org/llama.cpp/blob/v1.1.0/docs/android.md),
[license](https://github.com/ggml-org/llama.cpp/blob/v1.1.0/LICENSE)

Gemma 3 1B is an alternative rather than the initial candidate: its official
repository requires accepting its own usage conditions. No gated files were
accessed or terms accepted here; its distinct licensing/setup adds work before
redistribution or import can be supported.
[Official repository](https://huggingface.co/google/gemma-3-1b-it),
[terms](https://ai.google.dev/gemma/terms)

## Proposed implementation boundaries

These are engineering proposals, not implemented features:

- Keep optional files outside the APK and import with Android's document picker
  into app-private storage. Show model source/license/size before copying. Reject
  archives, mismatched magic/type/metadata, incomplete copies, oversized files
  and mismatched pinned hashes. Record exact byte count during the eventual
  authenticated download/import; atomically replace only a verified complete file.
  Keep remove-model and free-space checks explicit.
- Build the chosen JNI sources at pinned revisions with their required notices,
  with no download-on-use path and no INTERNET permission. Start portable CPU
  arm64; do not assume a Helio G99 GPU/backend or newer ARM instructions work.
- Foreground push-to-talk first: explicit microphone grant, recording indicator,
  short bounded utterances, cancel, transient PCM/text and deletion on close.
  Do not add background listening, system recognizer/cloud fallback, call
  recording or access to the other party's audio.
- A model may propose a bounded intent/query only. Existing safe-number checks,
  actual providers, disambiguation and a fresh user confirmation retain sole
  authority to dial/send. Invalid or ambiguous output fails closed. Imported
  documents/transcripts must not become executable instructions.
- Show truthful absent/loading/unsupported/error states. A text generation
  result never proves a contact exists. Retain no prompts, audio or contact
  payloads in logs. Persistent memory/transcripts need separate opt-in controls
  and deletion/backup decisions.

## Actual benchmark still required

All results in `assessment.json` are null. Emulator functional correctness and
workstation throughput must be reported separately from physical ARM results.

1. Build both JNI targets and verify arm64 ABI loading on Android 13 before any
   advertised integration. Verify airplane-mode behavior, no sockets/network
   permission, microphone denial/revocation/cancel and process recreation.
2. Use consented Hebrew recordings or appropriately licensed public evaluation
   audio, with an explicit transcription/reference and source/license. Include
   names, Israeli numbers, mixed Hebrew/English, near-duplicate names, silence,
   noise and speech unrelated to calling. Keep a held-out set; do not report
   training/tuning examples as evaluation.
3. Report raw counts plus WER/CER, contact-name/entity errors and exact numeric
   identity accuracy; independently check that poor ASR cannot trigger dialing.
   For the LLM report intent/argument match, grounded-result correctness,
   malformed-output rate and refusal/confirmation regressions.
4. Measure cold load, first and complete result latency, real-time factor,
   peak app/native PSS, repeated-run variance, storage, battery/temperature and
   interruption behavior while Telecom is active. Record OS/device/model hashes,
   thread count, context/utterance/output caps, quantization and build mode.
5. Compare deterministic text baseline, ASR-only and optional model. Start short
   context/output and one loaded engine at a time; 8 GB total device RAM is not
   8 GB available to DA CALLER. Establish practical budgets from actual owner
   hardware or explicitly leave that performance unverified.

No recording/transcription/summary capability, permanent signing, matching-key
update path or official publication approval follows from this assessment.

