# Local model status and file inspection: actual scope and preflight

The new non-exported `ModelManagerActivity` is reachable from the existing final
Settings card. No numeric section preference was renumbered. Both model slots
remain optional; the dialer works without either. The screen asynchronously reads
actual absent, hash-verified stored/engine-unavailable, corrupt or unavailable
private storage. Corrupt pointers never acquire a guessed deletion identity.
Deletion requires explicit confirmation bound to the displayed generation, with
separate stale-selection and uncertain-cleanup feedback. Closing cannot undo a
deletion already started. No contacts, calls, archive or settings are deleted.

**Inspection is not import.** `ACTION_OPEN_DOCUMENT`, `OPENABLE`, `EXTRA_LOCAL_ONLY`
and read-only `content://` access open only an explicitly selected file. No URI
grant is persisted, no bytes are retained/activated and no network/microphone or
broad-storage permission is added. Actual bytes are bounded to2GiB, hashed to EOF
and successfully closed before a digest is shown. Filename/MIME/reported length
do not establish identity. Four `GGUF` bytes identify only a prefix, never a
valid/compatible/licensed model. Unknown, empty, oversized, failed and cancelled
reads do not expose a partial hash. Import/download and inference remain absent
until a complete authenticated catalog and real format/engine validation exist.

Application-context sessions survive rotation; observers/dialogs belong to the
Activity. Cancellation marks intent immediately and independently closes the
stream/cancels provider opening off the UI and read executors. The UI says
Cancelling until the actual reader exits. A process-wide gate prevents unbounded
new readers behind an uncooperative provider. Close/Back suppress late results.
Only a monotonically advancing picker request counter is saved; no URI, import,
inspection or deletion is automatically replayed after process death. English,
Hebrew, RTL, light/dark/AMOLED, scrolling and modern native bar handling are used.

Actual local verification:542uniquehost/50classes,196Python contracts
(160CI-selected), debug and Androidtest builds, lint0errors/19warnings PASS using
authorized `--offline` caches. The19 new host cases comprise10actual stream/hash/
cancellation cases,8screen/real-descriptor/lifecycle/deletion/theme cases and1
Settings route/preserved-section-preference case. The first focused run had one
test expectation failure because Robolectric records one launch in two queues;
both queues are now consumed/checked and the final25focused run passed. The
initial corrupt-pointer UI classification was also corrected with a regression.
Six synthetic tooling contracts reject contradictory raw completion/identity,
fake readiness, wrong palette/font/RTL, reused/mutated PNGs, forged restoration
booleans and missing original gates. Failure plus pull timeout preserves raw
output and still attempts exact radio/font restoration.

All main/host inputs were unchanged during the542case run. A later native-only
bounded layout wait retains the same exact visibility assertion; final compilation
is separately recorded. The final238input manifest is checked against disk.
Original scripts for the nine historical gates, existing44default test methods,
permanent signing identity, policy/pins and version contracts remain unchanged.
The actual main APK DEX excludes both new test fixtures and the old test runner/
backup provider; CI now also enforces that exclusion.

An additive explicit `model_center_phase` is implemented in the test-only runner.
It runs after all44main native cases and the restarted denied/restoration/nine
gates, before the unchanged same-key upgrade probe. The host saves raw state
before parsing, requires a disposable API33 emulator, enables airplane mode with
Wi-Fi off/font1.3, retains verbatim instrumentation output and18actual compositor
captures, and restores every original radio/font state even after capture failure.
Native code checks6actual palette/RTL/font observations, missing slots, real
descriptor byte counts/hash despite deceptive metadata, prefix-only feedback,
empty/non-content errors, cancelled/stale generation-bound deletion and exact
other-slot/private-sentinel preservation. Independent cleanup attempts each owned
resource and restores the exact original preferences; unknown selections are
never deleted. Native picker launch is intercepted to return a test-only local
provider: this does not prove manual DocumentsUI selection, real model import,
blocked-provider native cancellation, inference or8GB performance.

**The new native phase has not yet executed.**18newPNG/300total automatic capture
targets and native checks are requirements, not achieved results. Fresh CI/native
and actual new visual review remain required before claims or APK delivery.

The separate previous c055 audit proves CI47065151401:523host/48classes,
44main native + restarted-denied/restoration,9gates/282automaticPNGs and actual
same-permanent-key code24 -> test-onlycode25 install-r/data preservation/cleanup.
The independent clean-source replay and actual SDK/pulled-byte checks are kept
under `previous-c055-audit`; no full fresh c055 visual review or APK delivery is
claimed. The previously delivered test APK is still **db4b543**, artifact15679896834,
SHA256aba0e12c699fc08e0788afd44c6d89fcceced36cd0efd3771e2f6bb500e99922;
do not resend it or attach its proof to new bytes. All3owner secrets remain
accepted. Owner-independent backup, full visual approval and official publication
remain unconfirmed/closed. No additional key, secret upload, NEX/PR7 work or
schedule change is performed.
