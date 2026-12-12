# Actual confirmed-call failure and current synchronization repair

CI47125337937 on31bb648 completed FAILURE. Validation genuinely passed542unique
host cases/50classes,160CI tooling+68business contracts, builds/lint and the
approved permanent APK signature. Main Android instrumentation executed all44
cases:43PASS/1FAIL. The sole failure is
`testAssistantExplicitConfirmedCallUsesActualTelecom`, at the native end-button
geometry check (original line389). The restarted denied phase, its restoration,
the new model-center phase and the upgrade probe did not execute. No new APK
is approved for delivery and no300-frame/native model-center claim is made.

`actual-ci-failure.zip` retains the authentic44-case JUnit, failing-case raw
logcat, original connecting capture and original failure capture, artifact
digest audit, validation boundary and actual public-certificate verification.
Both images were actually viewed. The connecting capture is visually incomplete:
the hangup bottom is clipped and adjacent labels lack clear separation. The
later ACTIVE failure frame shows the complete hangup and separated labels.
This is not a full visual review or proof that the connecting layout is sound.

Raw logcat observes DIALING14:34:49.629UTC -> ACTIVE14:34:51.648UTC. Production
`CallScreenActivity.refresh()` replaces the dock when the call state changes.
The original test retained one end-button View throughout its12-second geometry
wait. A retired View during that transition is a source/log-supported race
hypothesis; the original failure did not retain attachment/AX geometry, so its
exact per-view cause is not claimed as directly observed.

The repair adds an actual ACTIVE-state wait for the same confirmed Call and
session token, resolves the current production end control, requires the
original two stable exact physical/global/AX observations before capture, then
resolves the current owned ACTIVE end again before the unchanged native pointer
tap. Exact owned Telecom disconnect/service-unbind/provider-row/cleanup checks
remain. Geometry timeout now retains numeric bounds, attachment/layout/focus,
current-view identity and owned-call state flags, without view text, queries,
contact data or a whole-window dump. Its original exception still fails the
case. No geometry tolerance, timeout, minimum touch size or native-case ID was
weakened; all nine verifier scripts/signing/upgrade helpers remain byte-identical.

Actual local verification:20focused CallScreenActivity host cases PASS, including
one new same-Activity DIALING->ACTIVE/current-hangup regression across all five
styles;160CI-selected Python contracts PASS; debug and Androidtest builds PASS;
lint0errors/19warnings. The prior542-case CI result is separate: a full current
host run has not been performed locally. Main production sources are unchanged.
Fresh44/44, restarted denied/restoration, new model-center18captures, same-key
upgrade and actual visual review remain required. Owner-independent backup,
official publication, real model import/inference and8GB measurements remain
unconfirmed/unavailable.
