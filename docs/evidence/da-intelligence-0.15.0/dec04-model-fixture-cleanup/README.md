# Model fixture ownership and compositor export — 4 December2026

Source review found that the native model-center fixture discarded
`ExternalModelStore.Result.cleanupPending` when replacing its AI fixture.
Selection cleanup alone could therefore miss an older owned generation while
claiming full fixture cleanup. This is a confirmed source/protocol gap, not an
observed native filesystem failure.

The fixture now records each published generation and its current slot ownership
before rejecting pending cleanup. Finally still attempts every independent
cleanup and verifies that all owned generation directories are absent, using
NOFOLLOW checks. Success requires exactly three tracked generations, including
the replaced AI generation. The host requires the explicit removal flag and an
integer count3; missing fields, false/numeric flags and wrong/boolean counts fail.
Seven new negative subcases are included in one additional tooling test.
A synthetic record reporting only two removed generations actually passes the
old gate and fails the new gate; this is protocol proof, not native execution.

The fixture also uses the established capture route: app-owned external files
first, then UiAutomation shell export into a fresh nonce directory in Downloads.
The app UID no longer writes directly to shared Downloads. Fixed paths and
bounded direct-command output, exact directory readback and exported SHA/path are checked; the host still requires exact
pulled PNG hashes, strict480x854 format and all18 distinct compositor frames.
This avoids an unverified scoped-storage assumption without adding permissions;
no observed EACCES is claimed.

Actual local checks:178 CI-selected tooling tests,11 focused model-protocol
cases, AndroidTest APK compilation/build and lint0errors/19warnings passed.
The first offline build completed33s; corrected export source was built/linted
again successfully (exact final timing/tasks in the retained excerpt). Raw tooling and
synthetic negative receipts are retained; Java proxy/CA option lines are omitted
from the build excerpt, with the full log kept privately. Production and host
unit-test sources, original44 native case sources, original9 gates, workflow,
signing, upgrade and version contracts are unchanged from5bf6247. The earlier
actual546 host cases for identical main/host inputs are reused, not rerun here.

The same read-only reviewer hit an actual displayed6AM usage boundary; no new
agent/model/account or CI was used to bypass it. A normal07:05UTC resumption is
after that boundary. The same reviewer resumed normally and gave source GO. Review found and root
corrected an intermediate mistake: UiAutomation runs argv directly and does not
parse shell operators. Final code uses direct mkdir/ls/cp/sha256sum commands,
with exact destination SHA/path checks. Initial empty ls output does not alone
prove ENOENT; post-creation readback and all current exported bytes must pass.
No intermediate export implementation was called native-tested. Fresh CI
remains distinct from this local/source proof.
The Maven backoff03:21:22UTC has elapsed; before one branch advance, recheck HEAD
and every active run. Include941 cache policy,5bf research and this fix in one
fast-forward from4ad2d0c, not separate intermediate pushes.

Fresh44/native/restarted-denied/restoration/nine-gate/model18/upgrade/full visual
proof is still required. No new permanent-signed APK or delivery, actual model
import/inference, manual DocumentsUI, ELCH/license/8GB or owner-backup approval is
claimed. Existing secrets were accepted. No new key, secret upload, historical
pin/gate relaxation, other-product/PR7 or schedule change.
