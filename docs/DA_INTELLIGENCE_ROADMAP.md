# DA Intelligence — owner-authorized roadmap (updated 2026-12-02)
Owner explicitly authorized implementation on 2026-11-26 after receiving the 0.14.0 tested debug APK. Keep 0.14 finishing and permanent signing independent of AI changes.
- Hebrew/English natural language dialing, contact/business search, missed calls, call history queries, reminders and settings commands.
- Both speech and AI models are OPTIONAL, EXTERNAL files only. Never place weights in the APK; the basic dialer must work completely without them. Engines may be packaged, subject to license and actual compatibility checks. Import local files through Android SAF without network. Separately implement deliberate user-initiated downloads from authenticated authorized sources, with hash/format/license/compatibility/free-space checks, progress, cancellation, replacement/deletion and honest errors. Inference remains offline, with no personal-data uploads. The current APK still has no network permission or model engine; this requirement authorizes a narrowly scoped download boundary when implemented, not general networking or cloud inference.
- Prefer the Hebrew Offline Dictation1.10.1 ARM64/ELCH model for Hebrew contact voice search only after authenticating its identity/files/license from accessible authorized sources. Do not extract or redistribute its APK/weights without permission or modify NEX. A publicly licensed upstream Zipformer lead does not authenticate that specific release. Measure Hebrew accuracy, latency, RAM and battery on an actual8GB device; model sizes and GGUF are options, not proved compatibility.
- If supported and explicitly authorized, local call recording/transcription and summaries, extracted tasks, calendar events and reminders; recording and both-side audio require actual device validation and user controls.
- Per-contact memory, notes, commitments, searchable transcripts, daily brief, unanswered-call follow-up, local spam heuristics, duplicate contacts, usage statistics, SMS drafting and habit-based suggestions.
- Assistant tab/button and optional dynamic island integration, privacy-first local storage, opt-in retention and deletion; explicit confirmation for dialing, sending, destructive actions and calendar writes. Never fabricate contact matches or transcript facts.
- Keep app identity, offline behavior, archive, backups, business data, call screens, navigation and all signing/publication safeguards. No changes to NEX, DA PUSH or other products.

## Phase 1 in progress

4 December07UTC: stricter native fixture ownership tracks/removes all3 model
generations, rejects pending cleanup and missing host evidence; captures use
app-owned files then checked shell export.178 tooling/11 focused/AndroidTest
build/lint PASS; production/host/original44/nine gates unchanged, no new native
execution or model inference claim. See dec04-model-fixture-cleanup. Backoff
elapsed; fresh HEAD/no-active guard then one advance including941/5bf/fix.

4 December 02UTC source research: the exact Eigen5.0.1 archive and both consumer
pin/Git blob receipts are verified; primary/per-file notices are collected.
There is no active MPL-only guard. All four actual ORT publisher-ZIP native
libraries match the inspected AAR byte for byte, but its LICENSE/NOTICE are absent
and the exact Microsoft ref is unavailable. Full source/license/runtime proof
remains open. See dec04-primary-source-audit. App/workflow/scripts/models are
unchanged; no new tests. Preserve the941 cache candidate,03:21:22UTC backoff and
all native/upgrade/visual/ELCH/8GB/backup requirements. Save an unadvanced research
checkpoint; no early CI, Maven request or branch advance.

4Dec01UTC:4ad2d0c CI47242521154 passes177tooling/68business/fourSDKcache0GET;
hosttest compilation hits MavenCentral429 before host/native/model18/upgrade.
Trusted-repo Gradlemetadata persistence candidate is configuration-only,177tooling
PASS/app+gates unchanged; actualcachewrites/newnative notverified. Saveunadvanced
checkpoint, noCI/Maven/branchmove before chosen03:21:22UTC; thenfreshHEAD/noactive
andoneCI. See dec04-gradle-cache-persistence. Preserve allmodel/ELCH/license/
8GB/native/upgrade/visual/ownerbackup requirements; no fakecapability or release.

4Dec: dc678e1/CI47224349010 resolves actualruntime SDK/bootstrap failure;
543host/177tooling/68business/permanentAPKsignature PASS. Native43/44 exposes
one real Graphite/light/font1.3navigation-contrast failure before denied/model18/
upgrade. Candidate ownership/focus resync + diagnostics now actually pass546
host/177tooling/builds/lint0err19warn offline; same new regression actually fails
on oldproduction. Fresh native/model/upgrade/visual remain required, all old
helpers/pins/44IDs/contrast gates preserved. See dec04-call-bar-ownership.
No inference/import/ELCH/license/8GB, backup or final-release claim; no overlap.

3Dec22UTC: c7390da CIattempt2 blocked at Robolectric SDK HTTP429 (85/543pass,
458bootstrapfailures,0skip). Verified public four-SDK cache/CI-only offline
workers now actually pass543host/177tooling/68business/builds/lint0err19warn
locally without registry requests. App/old9/signing/upgrade unchanged. Save
checkpoint; do not advance PR8/triggerCI before chosen23:06:57UTC backoff and
fresh noactive/HEAD check. Actualad2 visual282review now complete274PASS+8
explicit OSshade caveats, no blanketGO. Fresh CI/model18/upgrade remain open.
Real external model import/download/engine/inference/ELCH/license/8GB work
still pending; no capability or release claim. See dec03-robolectric-cache.

Newestad2c03f/CI47131214716 actually passes543host/44main native/restarted denied
and restoration, with9independently replayed gates/282automatic PNGs. Model
instrumentation/18captures and upgrade did not execute: direct airplane setup
and restore broadcasts failed. A Python-only supported ConnectivityService
control/raw-command-evidence repair now passes10focused/164CI contracts; actual
API33/model/upgrade/fullvisual still pending. App/old9/signing/upgrade unchanged.
See dec03-airplane-control. No newAPK, real import/inference or release claim.

Newest actual31bb648/CI47125337937:542host validation/signing PASS but43/44main
native; assistant confirmed-call geometry failed during the observed Telecom
DIALING->ACTIVE transition. The restarted denied/model-center/upgrade phases
did not run. Current bounded same-owned-active-call/current-end synchronization
and numeric-only failure diagnostics retain all original geometry/44IDs/nine
gates;20focusedhost/all5styles transition case,160tooling/builds/lint PASS, fresh
native/visual pending. No300frame/model-center/inference/newAPK claim. See
dec03-native-call-transition and the34document license-closure-followup audit;
complete engine binary/model/license/inference proof remains open.

Current model-center slice is implemented: nonexported Settings screen, actual asynchronous private-slot status, generation-bound confirmed deletion and read-only SAF file inspection with bounds/EOF SHA/cancellation/lifecycle protection. Import/download/catalog/real-format validation and engines remain unavailable; prefix detection never means readiness. Actual542host/50classes+196Python/builds/lint0err19warn PASS. Separate model-center native phase is implemented but NOT executed: original44/nine gates preserved,13newchecks/18PNGs after airplane/WiFi/font setup/restoration; manual DocumentsUI/real-model import/inference/8GB remain unproved. See dec03-model-center-local. c055 parent CI47065151401 independently audited PASS44/denied/upgrade, no fresh fullvisual claim or new APK delivery; do not resend the already-delivered db4 test APK.

Latest actual checkpoint: db4b543/CI47020354420 succeeds520host/48classes,44main native + restarted denied/restoration,9gates/282PNGs and permanent same-key baselinecode24 -> test-onlycode25 install-r with exact test-data/UID preservation and cleanup. Independent downloaded/installed byte/signature/raw-protocol/gate replay PASS. All282originals actually viewed:276PASS +6app-content passes with explicit stocknotification-shade navigation-contrast caveats,0app-contentfail/0unreviewed; no blanket fullvisual/official-release approval. Both prior app-owned callbar/deniedfeedback defects are fixed. Owner backup remains unconfirmed. Following source additionally binds import confirmation to the displayed generation before opening sources;29focused storage cases and full local523host/48classes+190Python/debug+Androidtest/lint0err19warn pass; fresh new-source CI remains required. See dec03-tested-permanent-baseline.

Actual public sherpa2.0.3 engine AAR bytes/hash/ZIP/ABI/compiled API inspected, not integrated or loaded. It contains no separate weight entries and no licenses/notices; exact transitive redistribution closure still needed. Raw-pointer lifecycle/no native cancel/Kotlinstdlib requirements are documented in research/sherpa-onnx-2.0.3-dec03. Exact ELCH identity/license, Zipformer tokens hash, real format/compatibility/inference/airplane-mode and8GB measurements remain unverified; the catalog stays disabled. Before real import UI, use displayed expectedGeneration, never arbitrary file/hash/sidecar-created trusted specs; provide honest stored/missing/corrupt state, bounded inspection only if clearly labelled, cancellation on an independent executor and no automatic replay after process death.

Latest continuation:94d8673/CI46963819643 genuinely passes493host,44main native, restarted denied/restoration, nine gates/282frames and same-key0.15/code24 -> test-onlycode25 install-r/data preservation. Full visual review of all282 original frames found280PASS/1FAIL/1INCOMPLETE; native navigation contrast and denied-response capture are being strengthened, so no visual/release approval or APK delivery. No model/speech/summary capability is claimed.

ExternalModelStore now provides a package-private, transport-independent storage foundation with26 synthetic host transaction cases: exact multi-file sizes/hashes, reviewed-spec-bound license receipt, disk/cancellation, complete generation audits, atomic selection/readback, conservative uncertain-publication handling, stale-confirmation-safe deletion and scoped staging recovery. It is not wired to UI, SAF, a catalog or an engine. A format validator must be supplied; the test validator recognizes only explicit synthetic fixtures. State is STORED_HASH_VERIFIED_ENGINE_UNAVAILABLE, never inference-ready. Actual SAF/Android-filesystem/airplane-mode/model-format/inference/model-data upgrade checks remain pending. Before attaching engines, coordinate active readers with replacement/deletion; paths currently have no reader lease.

## External model center implementation sequence

1. Add a non-exported model-management screen reachable from Settings. Use SAF `ACTION_OPEN_DOCUMENT`, `CATEGORY_OPENABLE`, local-only request and `content://` streams. Copy into private `noBackupFilesDir/models`; do not retain external URI access or include weights in settings/archive backups. Unknown or incompatible files must not become active models.
2. Use bounded streamed hash/format validation against a reviewed catalog and explicit license acknowledgement. Check free space before/during writes; cancel must close the stream. Write a same-filesystem staging file, sync, then atomically select an immutable digest-named file only after every check. Failed/cancelled replacements preserve the prior selected model. Deletion is scoped to owned model files and explicitly confirmed.
3. Show absent/importing/verifying/stored-engine-unavailable/error states honestly. A valid file hash/header alone is not an inference capability. Enable inference only after a real compatible pinned engine can load it. A missing model must leave contacts, dialer, call screens, archive, backup and deterministic assistant working.
4. Add an isolated HTTPS download implementation after source/license/hash/catalog review. Explicit consent precedes each transfer; no automatic/background model acquisition, user-query/contact/transcript payload, arbitrary URL or silent redirects. Cancellation, size/disk bounds, same verification/atomic replacement and failure retention apply. Keep every historical offline/publication gate unchanged; update only the current download-specific privacy contract when real networking is added.
5. Bind external local AI proposals to narrow read-only local contacts/aliases/activity, call history and existing transcripts. Never invent transcript facts or contacts. Day planning/reminders and sensitive changes require preview/explicit confirmation. Personal memory/retention/deletion is opt-in; unsupported recording/audio/transcription must remain unavailable.
6. Execute airplane-mode SAF import and real inference, missing/wrong model, cancellation/replacement/deletion and same-key upgrade retention tests. Report actual engine/ABI/model bytes, Hebrew accuracy and memory measurements separately; no device/RAM/latency claim from metadata or emulation.

Historical initial foundation checkpoint:
Branch feature/da-intelligence-0.15 from 1a4926785a72bec25c188f9c5b74116c5b498c31. LocalAssistant.java is a deterministic bilingual proposal-only parser, with LocalAssistantTest.java coverage. No UI hookup, AI model, speech, database access, action execution or new APK yet. Next: read-only permission-aware actual contact/history/business query integration; explicit disambiguation and confirmation before calls; NEX assistant UI; test native behavior and offline performance. Do not log queries or add network permission. Keep unsupported commands explicit, no invented results. Choose next version only after test/release contract updates. Rebase or merge latest approved redesign corrections without overwriting concurrent work.

## Recorded offline model and Hebrew speech assessment

Recovered primary-source/license/Android integration assessment: [27 November research](research/local-model-hebrew-asr-2026-11-27/README.md). Its historical bundling suggestions are superseded by the external-only requirement above. [2 December ELCH/Zipformer research](research/external-models-2026-12-02.json) records the new lead and exact uncertainties. No weights, compiled runtime, inference, Hebrew accuracy or8GB-device performance have been verified.
